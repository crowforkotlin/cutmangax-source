import pathlib, re
edits = {
 "app/build.gradle.kts": [
   ('include("x86", "x86_64", "armeabi-v7a", "arm64-v8a")',
    'include("arm64-v8a")'),
 ],
 "lib_mangax/build.gradle.kts": [
   ('include("x86", "x86_64", "armeabi-v7a", "arm64-v8a")',
    'include("arm64-v8a")'),
 ],
}
for rel, pairs in edits.items():
    p = pathlib.Path(rel)
    t = p.read_text(encoding="utf-8")
    for old, new in pairs:
        if old not in t:
            print(f"NOT FOUND in {rel}: {old[:60]}")
            continue
        t = t.replace(old, new)
        print(f"patched {rel}: {old[:50]} -> {new}")
    p.write_text(t, encoding="utf-8")
