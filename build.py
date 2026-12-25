"""Build with an installed Android SDK and JDK. No network access is needed."""
import argparse
import os
from pathlib import Path
import secrets
import subprocess
import sys
import tempfile
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "build"
SDK = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or "missing-sdk")
ANDROID = Path(os.getenv("BLUESLATE_ANDROID_JAR", SDK / "platforms/android-35/android.jar")).resolve()
TOOLS = Path(os.getenv("BLUESLATE_BUILD_TOOLS", SDK / "build-tools/35.0.0")).resolve()
EXE = ".exe" if os.name == "nt" else ""


def run(*args, env=None):
    subprocess.run([str(a) for a in args], cwd=ROOT, check=True, env=env)


def compile_java(dest, dependencies, sources):
    dest.mkdir()
    run("javac", "-J-Duser.language=en", "-encoding", "UTF-8", "--release", "8", "-classpath", dependencies,
        "-d", dest, *sources)


def test(work, classes):
    generated = OUT / "generated"
    generated.mkdir(exist_ok=True)
    for case in ("sim", "profiles", "lifecycle", "classic_only", "keyboard_cases", "diagnostic_cases", "recovery", "foreground"):
        run(sys.executable, "-X", "utf8", "qa/" + case + ".py")
    stubs = [generated / (name + ".java") for name in
             ("RadioTest", "Profiles", "ConnectionService", "ClassicOnlyTest", "Recovery", "Foreground")]
    tests = work / "tests"
    compile_java(tests, classes, ["ReportTest.java", "qa/DescriptorTest.java", *stubs])
    for case in ("io.github.fhldall.blueslate.ReportTest", "io.github.fhldall.blueslate.DescriptorTest",
                 "io.github.fhldall.blueslate.RadioTest", "io.github.fhldall.blueslate.Profiles", "ConnectionService", "io.github.fhldall.blueslate.ClassicOnlyTest", "Recovery", "Foreground"):
        run("java", "-Dfile.encoding=UTF-8", "-cp", os.pathsep.join(map(str, (tests, classes))), case)
    run(sys.executable, "-X", "utf8", "qa/ble_timeout_probe.py")


def package(work, classes):
    aapt = TOOLS / ("aapt2" + EXE)
    zipalign = TOOLS / ("zipalign" + EXE)
    resources = work / "resources.zip"
    base = work / "resources.apk"
    run(aapt, "compile", "--dir", "res", "-o", resources)
    run(aapt, "link", "-I", ANDROID, "--manifest", "AndroidManifest.xml", "-o", base, resources)
    code = work / "code.jar"
    run("jar", "cf", code, "-C", classes, ".")
    dex = work / "dex"
    dex.mkdir()
    run("java", "-cp", TOOLS / "lib/d8.jar", "com.android.tools.r8.D8", "--min-api", "28",
        "--lib", ANDROID, "--output", dex, code)
    with ZipFile(base, "a", compression=ZIP_DEFLATED) as apk:
        apk.write(dex / "classes.dex", "classes.dex")
    aligned = work / "aligned.apk"
    run(zipalign, "-f", "4", base, aligned)
    run(zipalign, "-c", "4", aligned)
    return aligned


def sign(work, unsigned, key):
    env = os.environ.copy()
    if key is None:
        # A disposable certificate for one installation test. Never a release key.
        key = work / "ephemeral.p12"
        env["BLUESLATE_STORE_PASS"] = secrets.token_urlsafe(30)
        run("keytool", "-genkeypair", "-keystore", key, "-alias", "test",
            "-storetype", "PKCS12", "-storepass:env", "BLUESLATE_STORE_PASS",
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "365",
            "-dname", "CN=BlueSlate disposable test", env=env)
        name = "BlueSlate-test.apk"
    else:
        if ROOT in key.parents:
            raise SystemExit("Use a keystore outside this repository.")
        if not key.is_file() or not env.get("BLUESLATE_STORE_PASS"):
            raise SystemExit("Supply a PKCS12 keystore and set BLUESLATE_STORE_PASS.")
        name = "BlueSlate-signed.apk"
    signer = TOOLS / "lib/apksigner.jar"
    signed = work / "signed.apk"
    run("java", "-jar", signer, "sign", "--ks", key, "--ks-pass", "env:BLUESLATE_STORE_PASS",
        "--out", signed, unsigned, env=env)
    run("java", "-jar", signer, "verify", "--verbose", signed)
    run(TOOLS / ("zipalign" + EXE), "-c", "4", signed)
    signed.replace(OUT / name)
    print(OUT / name)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--test-only", action="store_true")
    mode.add_argument("--test-apk", action="store_true", help="sign with a one-time test certificate")
    mode.add_argument("--keystore", type=Path, help="external single-key PKCS12 file")
    args = parser.parse_args()
    if not ANDROID.is_file():
        raise SystemExit("Missing android.jar. Set ANDROID_HOME or BLUESLATE_ANDROID_JAR.")
    OUT.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=OUT) as tmp:
        work = Path(tmp)
        classes = work / "classes"
        compile_java(classes, ANDROID, sorted((ROOT / "src").rglob("*.java")))
        test(work, classes)
        if args.test_only:
            return
        aligned = package(work, classes)
        if args.test_apk or args.keystore:
            sign(work, aligned, args.keystore.resolve() if args.keystore else None)
        else:
            dest = OUT / "BlueSlate-unsigned.apk"
            aligned.replace(dest)
            print(dest)


if __name__ == "__main__":
    main()
