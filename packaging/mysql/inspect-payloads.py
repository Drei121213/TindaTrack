"""Inspect downloaded ZIPs and the existing image without running any payload.

This records evidence, not legal clearance. It never connects to MySQL, extracts
executables, reads database.properties, or changes Windows settings.
"""

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import zipfile


PROJECT = Path(__file__).resolve().parents[2]
IMAGE = PROJECT / "dist/app-image-day7-task3-v6/TindaTrack"


def project_file(value):
    """Reject paths outside this project, including links to another location."""
    path = Path(value)
    if not path.is_absolute():
        path = PROJECT / path
    path = path.resolve()
    if not path.is_relative_to(PROJECT) or not path.is_file():
        raise ValueError("Input must be an existing file inside this project.")
    return path


def digest(data):
    return hashlib.sha256(data).hexdigest().upper()


def file_digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest().upper()


def inspect_mysql(path):
    """Read only the vendor LICENSE and archive directory, never mysqld.exe."""
    with zipfile.ZipFile(path) as archive:
        license_name = "mysql-8.4.13.1-winx64/LICENSE"
        text = " ".join(archive.read(license_name).decode("utf-8").split())
        md5 = hashlib.md5(path.read_bytes()).hexdigest()
        return {
            "archive": path.relative_to(PROJECT).as_posix(),
            "sha256": file_digest(path),
            "md5": md5,
            "publishedMd5Matches": md5 == "d05e97a33b1bb0f49d88f09447bc3f9c",
            "signatureVerified": False,
            "licenseEntry": license_name,
            "licenseSha256": digest(archive.read(license_name)),
            "licenseHeading": "MySQL 8.4.13 Community",
            "headingCaveat": "8.4.13.1 archive retains an 8.4.13 license heading",
            "gplV2AndAdditionalPermissionFound": all(phrase in text for phrase in (
                "General Public License (GPLv2)",
                "additional permission to link the program",
                "separately licensed software",
            )),
            "microsoftRuntimeDllEntries": [
                name for name in archive.namelist()
                if any(part in PurePosixPath(name).name.lower()
                       for part in ("vcruntime", "msvcp", "ucrtbase"))
            ],
            "serverExecuted": False,
        }


def inspect_javafx(path):
    """Match notices/native files to the four modules actually shipped."""
    modules = {"javafx.base", "javafx.graphics", "javafx.controls", "javafx.fxml"}
    with zipfile.ZipFile(path) as archive:
        legal = []
        comparisons = []
        for entry in archive.infolist():
            parts = PurePosixPath(entry.filename).parts
            if len(parts) == 4 and parts[1] == "legal" and parts[2] in modules:
                if not entry.is_dir():
                    legal.append({"path": entry.filename,
                                  "sha256": digest(archive.read(entry))})
            if not entry.is_dir() and entry.filename.endswith(".dll"):
                packaged = IMAGE / "runtime/bin/javafx" / parts[-1]
                if packaged.is_file():
                    comparisons.append({"filename": packaged.name,
                                        "matches": file_digest(packaged)
                                        == digest(archive.read(entry))})
        return {"archive": path.relative_to(PROJECT).as_posix(),
                "sha256": file_digest(path), "legalFiles": legal,
                "nativeFileComparisons": comparisons,
                "comparisonCount": len(comparisons),
                "allComparedFilesMatch": bool(comparisons)
                and all(row["matches"] for row in comparisons)}


def inspect_image():
    """Check the existing public-payload allowlist, not the project/data folders."""
    manifest_path = IMAGE / "build-manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8-sig"))
    verified = 0
    expected = {manifest_path.resolve()}
    for entry in manifest["files"]:
        path = project_file(IMAGE / entry["path"])
        if not path.is_relative_to(IMAGE.resolve()):
            raise ValueError("Manifest entry leaves the image.")
        if file_digest(path) != entry["sha256"].upper():
            raise ValueError("Image hash mismatch: " + entry["path"])
        expected.add(path)
        verified += 1
    actual = {path.resolve() for path in IMAGE.rglob("*") if path.is_file()}
    if actual != expected:
        raise ValueError("Unreviewed or missing files in image.")
    app_jars = sorted(path.name for path in (IMAGE / "app").glob("*.jar"))
    with zipfile.ZipFile(IMAGE / "app/mysql-connector-j-9.7.0.jar") as archive:
        license_data = archive.read("LICENSE")
        license_text = license_data.decode("utf-8")
    return {
        "verifiedManifestEntries": verified,
        "applicationJars": app_jars,
        "testJarsPackaged": any("junit" in name or "opentest" in name
                                for name in app_jars),
        "connectorLicenseSha256": digest(license_data),
        "connectorUniversalFossExceptionFound":
            "Universal FOSS Exception, version 1.0" in license_text,
        "microsoftDlls": sorted(path.relative_to(IMAGE).as_posix()
                                for path in IMAGE.rglob("*.dll")
                                if any(part in path.name.lower()
                                       for part in ("msvcp", "vcruntime", "ucrtbase"))),
        "releaseCleared": False,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mysql-zip", required=True)
    parser.add_argument("--javafx-sdk-zip", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    output = Path(args.output)
    if not output.is_absolute():
        output = PROJECT / output
    output = output.resolve()
    if not output.is_relative_to(PROJECT / "target") or output.exists():
        raise ValueError("Choose a new output file inside this project's target folder.")
    output.parent.mkdir(parents=True, exist_ok=True)
    report = {
        "status": "Evidence only; license approval and release clearance pending",
        "mysql": inspect_mysql(project_file(args.mysql_zip)),
        "javafx": inspect_javafx(project_file(args.javafx_sdk_zip)),
        "existingImage": inspect_image(),
        "databaseAccessed": False,
        "servicesChanged": False,
        "payloadExecuted": False,
    }
    with output.open("x", encoding="utf-8") as stream:
        json.dump(report, stream, indent=2)
        stream.write("\n")
    print("Evidence saved: " + output.relative_to(PROJECT).as_posix())
    print("MySQL checksum: " + str(report["mysql"]["publishedMd5Matches"]))
    print("JavaFX native comparisons: " + str(report["javafx"]["comparisonCount"]))
    print("Release clearance: pending; no executable or database was run")


if __name__ == "__main__":
    main()
