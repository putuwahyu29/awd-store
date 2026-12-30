#!/usr/bin/env python3
"""Build APK Awd Store manual tanpa Gradle daemon: aapt2 + kotlinc + d8 + apksigner.

Memakai cache dependensi + toolchain yang sama dengan WatchShutter
(~/workspace/android-toolchain/manual). Jalur Gradle biasa juga tersedia
lewat ./gradlew bila jaringan mengizinkan unduh dependensi.
"""
import os, shutil, subprocess, sys, zipfile
from pathlib import Path
import xml.etree.ElementTree as ET

HOME = Path.home()
PROJ = HOME / "workspace/awd-store"
TOOL = HOME / "workspace/android-toolchain"
MANUAL = TOOL / "manual"
SDK = TOOL / "android-sdk"
JAVA = TOOL / "jdk-17.0.21.1+2/bin/java"
JAVAC = TOOL / "jdk-17.0.21.1+2/bin/javac"
KEYTOOL = TOOL / "jdk-17.0.21.1+2/bin/keytool"
ANDROID_JAR = SDK / "platforms/android-35/android.jar"
BT = SDK / "build-tools/35.0.0"
WORK = MANUAL / "build-awdstore"
OUT_APK = PROJ / "app/build/outputs/apk/release/app-release.apk"

def run(cmd, **kw):
    print("+", " ".join(str(c)[:160] for c in cmd), flush=True)
    env = kw.pop("env", None) or dict(os.environ)
    env["PATH"] = str(TOOL / "jdk-17.0.21.1+2/bin") + ":" + env.get("PATH", "")
    env.setdefault("JAVA_HOME", str(TOOL / "jdk-17.0.21.1+2"))
    r = subprocess.run([str(c) for c in cmd], capture_output=True, text=True, env=env, **kw)
    if r.returncode != 0:
        print(r.stdout[-4000:]); print(r.stderr[-4000:])
        raise SystemExit(f"GAGAL: {cmd[0]} exit {r.returncode}")
    return r

def main():
    if WORK.exists():
        shutil.rmtree(WORK)
    (WORK / "aar").mkdir(parents=True)
    exclude_artifacts = {
        "lifecycle-livedata", "lifecycle-viewmodel", "lifecycle-viewmodel-ktx",
        "lifecycle-common-java8",
        # anchor KMP (duplikat modul dengan varian -jvm/-android)
        "lifecycle-common", "annotation", "collection",
        "kotlinx-coroutines-core", "atomicfu", "kotlin-stdlib-common",
        "collection-ktx",
        "kotlin-stdlib-jdk7", "kotlin-stdlib-jdk8",
        "camera-camera2", "camera-core", "camera-extensions",
        "camera-lifecycle", "camera-video", "camera-view",
        "jna", "jna-platform",
    }
    deps = [Path(l.strip()) for l in (MANUAL / "deps.txt").read_text().splitlines() if l.strip()]
    deps = [d for d in deps if d.parent.parent.name not in exclude_artifacts]
    aars = [d for d in deps if d.suffix == ".aar"]
    jars = [d for d in deps if d.suffix == ".jar"]
    print(f"{len(aars)} AAR, {len(jars)} JAR")

    # Ekstrak AAR
    lib_dirs = []
    for aar in aars:
        name = aar.parent.parent.name + "-" + aar.parent.name
        dest = WORK / "aar" / name
        dest.mkdir(parents=True)
        with zipfile.ZipFile(aar) as z:
            z.extractall(dest)
        lib_dirs.append(dest)

    # Classpath compile: classes.jar tiap AAR + jar libs di AAR + JAR deps
    cp = [str(ANDROID_JAR)]
    for d in lib_dirs:
        if (d / "classes.jar").exists():
            cp.append(str(d / "classes.jar"))
        libs = d / "libs"
        if libs.exists():
            cp += [str(j) for j in libs.glob("*.jar")]
    # JAR deps kecuali yang hanya untuk build (manifest-merger dkk tetap boleh, tidak masuk dex nanti)
    build_only = ("manifest-merger", "kotlin-compose-compiler", "sdklib", "repository",
                  "jimfs", "protobuf", "gson",
                  "sdk-common", "dvlib", "ddmlib", "layoutlib", "aapt2-proto",
                  "bcpkix", "bcprov", "jaxb", "istack", "FastInfoset", "txw2",
                  "httpclient", "httpcore", "httpmime", "commons-compress",
                  "commons-codec", "commons-logging", "kxml2", "jna", "truth",
                  "hamcrest", "junit", "auto-value", "findbugs", "javax.activation",
                  "jakarta", "javax.inject", "trove4j", "kotlin-reflect")
    runtime_jars = []
    for j in jars:
        if any(b in j.name for b in build_only) or "kotlin-compiler" in j.name or "trove" in j.name:
            continue
        cp.append(str(j))
        runtime_jars.append(j)

    # --- Merge manifest: app + library (sederhana: gabung permission & komponen) ---
    ANDROID_NS = "http://schemas.android.com/apk/res/android"
    ET.register_namespace("android", ANDROID_NS)
    app_manifest = PROJ / "app/src/main/AndroidManifest.xml"
    tree = ET.parse(app_manifest)
    root = tree.getroot()
    # AGP mengisi package/version dari gradle; manual: set di sini
    root.set("package", "com.awd.store")
    root.set(f"{{{ANDROID_NS}}}versionCode", "11")
    root.set(f"{{{ANDROID_NS}}}versionName", "1.0.2")
    if root.find("uses-sdk") is None:
        sdk_el = ET.Element("uses-sdk")
        sdk_el.set(f"{{{ANDROID_NS}}}minSdkVersion", "26")
        sdk_el.set(f"{{{ANDROID_NS}}}targetSdkVersion", "35")
        root.insert(0, sdk_el)
    app_el = root.find("application")
    existing_perms = {p.get(f"{{{ANDROID_NS}}}name") for p in root.findall("uses-permission")}
    existing_components = set()
    for tag in ("activity", "service", "receiver", "provider"):
        for el in app_el.findall(tag):
            existing_components.add((tag, el.get(f"{{{ANDROID_NS}}}name")))
    for d in lib_dirs:
        mf = d / "AndroidManifest.xml"
        if not mf.exists():
            continue
        try:
            lib_root = ET.parse(mf).getroot()
        except ET.ParseError:
            continue
        lib_pkg = lib_root.get("package", "")
        for perm in lib_root.findall("uses-permission"):
            name = perm.get(f"{{{ANDROID_NS}}}name")
            if name and name not in existing_perms:
                root.append(perm); existing_perms.add(name)
        lib_app = lib_root.find("application")
        if lib_app is None:
            continue
        for child in list(lib_app):
            tag = child.tag.split("}")[-1]
            if tag in ("activity", "service", "receiver", "provider"):
                name = child.get(f"{{{ANDROID_NS}}}name") or ""
                if name.startswith("."):
                    name = lib_pkg + name
                    child.set(f"{{{ANDROID_NS}}}name", name)
                if (tag, name) in existing_components:
                    continue
                if name in ("androidx.startup.InitializationProvider",
                            "androidx.profileinstaller.ProfileInstallReceiver"):
                    continue
                # provider authorities placeholder
                auth = child.get(f"{{{ANDROID_NS}}}authorities")
                if auth and "${applicationId}" in auth:
                    child.set(f"{{{ANDROID_NS}}}authorities",
                              auth.replace("${applicationId}", "com.awd.store"))
                app_el.append(child); existing_components.add((tag, name))
            elif tag == "meta-data":
                app_el.append(child)
    merged_manifest = WORK / "AndroidManifest.xml"
    tree.write(merged_manifest, encoding="utf-8", xml_declaration=True)
    print("manifest merged")

    # --- aapt2 compile res app + library ---
    flat_dir = WORK / "flat"; flat_dir.mkdir()
    res_dirs = [PROJ / "app/src/main/res"] + [d / "res" for d in lib_dirs if (d / "res").exists()]
    flats = []
    for i, res in enumerate(res_dirs):
        if not any(res.rglob("*")):
            continue
        out = flat_dir / f"res{i}.zip"
        run([BT / "aapt2", "compile", "--dir", res, "-o", out])
        flats.append(out)
    print(f"{len(flats)} flat res")

    # Paket library untuk R classes
    extra_pkgs = []
    for d in lib_dirs:
        mf = d / "AndroidManifest.xml"
        if mf.exists():
            try:
                pkg = ET.parse(mf).getroot().get("package")
                if pkg and pkg != "com.awd.store":
                    extra_pkgs.append(pkg)
            except ET.ParseError:
                pass
    gen_dir = WORK / "gen"; gen_dir.mkdir()
    unsigned = WORK / "unsigned.apk"
    cmd = [BT / "aapt2", "link", "-I", ANDROID_JAR, "--manifest", merged_manifest,
           "--java", gen_dir, "--min-sdk-version", "26", "--target-sdk-version", "35",
           "--version-code", "11", "--version-name", "1.0.2",
           "--auto-add-overlay", "-o", unsigned]
    if extra_pkgs:
        cmd += ["--extra-packages", ":".join(sorted(set(extra_pkgs)))]
    # aset library
    for d in lib_dirs:
        if (d / "assets").exists() and any((d / "assets").rglob("*")):
            cmd += ["-A", d / "assets"]
    cmd += flats
    run(cmd)
    print("aapt2 link OK")

    # --- Compile R.java ---
    r_sources = [str(p) for p in gen_dir.rglob("*.java")]
    classes_dir = WORK / "classes"; classes_dir.mkdir()
    if r_sources:
        run([JAVAC, "-cp", ANDROID_JAR, "-d", classes_dir] + r_sources)
    print(f"R.java: {len(r_sources)} file")

    # --- Compile Kotlin ---
    compose_plugin = MANUAL / "compose-plugin.jar"
    sources = [str(p) for p in (PROJ / "app/src/main/java").rglob("*.kt")]
    print(f"{len(sources)} file Kotlin")
    kotlinc = MANUAL / "kotlinc/bin/kotlinc"
    env = dict(os.environ, JAVA_HOME=str(TOOL / "jdk-17.0.21.1+2"))
    run([kotlinc, "-classpath", ":".join(cp + [str(classes_dir)]),
         "-Xplugin=" + str(compose_plugin),
         "-jvm-target", "17", "-no-stdlib", "-d", classes_dir] + sources, env=env)
    print("kotlinc OK")

    # --- Dex ---
    dex_dir = WORK / "dex"; dex_dir.mkdir()
    app_jar = WORK / "app-classes.jar"
    with zipfile.ZipFile(app_jar, "w", zipfile.ZIP_DEFLATED) as z:
        for p in classes_dir.rglob("*"):
            if p.is_file():
                z.write(p, p.relative_to(classes_dir))
    dex_inputs = [app_jar]
    for d in lib_dirs:
        if (d / "classes.jar").exists():
            dex_inputs.append(d / "classes.jar")
        libs = d / "libs"
        if libs.exists():
            dex_inputs += list(libs.glob("*.jar"))
    dex_inputs += runtime_jars
    # R8 release: minify + shrink agar APK ringan.
    pg_conf = WORK / "r8-rules.pro"
    rules = [(PROJ / "app/proguard-rules.pro").read_text()]
    for d in lib_dirs:
        consumer = d / "proguard.txt"
        if consumer.exists():
            rules.append(consumer.read_text(errors="ignore"))
    pg_conf.write_text("\n".join(rules))
    run([JAVA, "-cp", SDK / "cmdline-tools/latest/lib/r8.jar",
         "com.android.tools.r8.R8",
         "--release", "--min-api", "26", "--lib", ANDROID_JAR,
         "--pg-conf", pg_conf, "--output", dex_dir] +
        [str(p) for p in dex_inputs])
    print("r8 OK:", [p.name for p in dex_dir.glob('*.dex')])

    # --- Kemas APK: unsigned (res+manifest) + dex + native libs ---
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as z:
        for dex in sorted(dex_dir.glob("*.dex")):
            z.write(dex, dex.name)
        for d in lib_dirs:
            jni = d / "jni"
            if jni.exists():
                for so in jni.rglob("*.so"):
                    arc = "lib/" + str(so.relative_to(jni))
                    if arc not in z.namelist():
                        z.write(so, arc)
    aligned = WORK / "aligned.apk"
    run([BT / "zipalign", "-f", "4", unsigned, aligned])

    # --- Sign debug ---
    keystore = MANUAL / "debug.keystore"
    if not keystore.exists():
        run([KEYTOOL, "-genkeypair", "-keystore", keystore, "-storepass", "android",
             "-keypass", "android", "-alias", "androiddebugkey", "-keyalg", "RSA",
             "-keysize", "2048", "-validity", "10000", "-dname", "CN=Android Debug,O=Android,C=US"])
    OUT_APK.parent.mkdir(parents=True, exist_ok=True)
    run([BT / "apksigner", "sign", "--ks", keystore, "--ks-pass", "pass:android",
         "--key-pass", "pass:android", "--out", OUT_APK, aligned])
    run([BT / "apksigner", "verify", "--print-certs", OUT_APK])
    print("APK JADI:", OUT_APK, OUT_APK.stat().st_size // 1024, "KB")

if __name__ == "__main__":
    main()
