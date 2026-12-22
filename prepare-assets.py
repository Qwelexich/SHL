#!/usr/bin/env python3
"""Install the subject weights from an offline release. No network or third-party modules."""
import argparse
import hashlib
import os
from pathlib import Path
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parent
DEST = ROOT / "app/src/main/assets/subject.dsk"
SIZE = 781_568_324
EXPECTED = "848cc1d50959b9eeb7860b1b41cee77bae5e07ea8836668bc0c1246a1612294c"
BLOCK = 1024 * 1024

def digest(stream, output=None):
    total = 0
    check = hashlib.sha256()
    while part := stream.read(BLOCK):
        total += len(part)
        if total > SIZE:
            raise ValueError("Файл больше ожидаемого")
        check.update(part)
        if output is not None:
            output.write(part)
    if total != SIZE or check.hexdigest() != EXPECTED:
        raise ValueError("Размер или SHA-256 не совпадает с выпуском 0.4")
    return check.hexdigest()

def from_stream(stream, dest):
    dest.parent.mkdir(parents=True, exist_ok=True)
    name = None
    try:
        with tempfile.NamedTemporaryFile(dir=dest.parent, delete=False, suffix=".part") as tmp:
            name = Path(tmp.name)
            digest(stream, tmp)
        # A concurrent build or a user-supplied model must not be overwritten.
        os.link(name, dest)
    finally:
        if name is not None:
            name.unlink(missing_ok=True)

def install(path, dest=DEST):
    if dest.exists():
        with dest.open("rb") as model:
            digest(model)
        return
    if path is None:
        raise ValueError("Передайте путь к APK или файлу .dsk")
    if path.suffix.lower() == ".apk":
        with zipfile.ZipFile(path, "r") as apk:
            files = [f for f in apk.infolist() if f.filename == "assets/subject.dsk"]
            if len(files) != 1 or files[0].file_size != SIZE:
                raise ValueError("В APK отсутствует модель нужного размера")
            with apk.open(files[0]) as source:
                from_stream(source, dest)
    else:
        with path.open("rb") as source:
            from_stream(source, dest)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Подготовить встроенную модель для Android-сборки")
    parser.add_argument("source", type=Path, nargs="?", help="Doska-0.4.apk или Doska-Subject-1.5B.dsk")
    args = parser.parse_args()
    try:
        install(args.source)
    except (OSError, ValueError, zipfile.BadZipFile, RuntimeError) as exc:
        parser.exit(1, f"Не удалось проверить модель. {exc}\n")
    print("Предмет 1.5B · SHA-256", EXPECTED)
