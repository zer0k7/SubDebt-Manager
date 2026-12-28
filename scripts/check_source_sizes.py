import pathlib
import sys
import tempfile

PROD_WARN_LINES = 350
PROD_SPLIT_LINES = 500
PROD_HARD_LIMIT = 1000

EXCEPTIONS: dict[str, str] = {
    "core/subdebt-core/src/lib.rs": "Single indivisible UniFFI #[uniffi::export] impl LedgerEngine facade delegating all logic to ffi_* modules (review if >600 lines)",
}

EXCLUDE_PARTS = {"target", "build", ".gradle", "jniLibs"}


def is_excluded(path: pathlib.Path) -> bool:
    parts = set(path.parts)
    if parts & EXCLUDE_PARTS:
        return True
    posix = path.as_posix()
    if "/java/com/subdebt/core/" in posix:
        return True
    return False


def is_test_file(path: pathlib.Path) -> bool:
    posix = path.as_posix()
    return "/tests/" in posix or "/src/test/" in posix or "/src/androidTest/" in posix


def scan_root(root: pathlib.Path) -> tuple[list[tuple[int, str]], list[tuple[int, str]]]:
    prod: list[tuple[int, str]] = []
    tests: list[tuple[int, str]] = []
    patterns = ("core/**/*.rs", "native/android/**/*.kt")
    seen: set[pathlib.Path] = set()
    for pat in patterns:
        for p in sorted(root.glob(pat)):
            if not p.is_file() or p in seen or is_excluded(p):
                continue
            seen.add(p)
            rel = p.relative_to(root).as_posix()
            count = len(p.read_text(encoding="utf-8").splitlines())
            if is_test_file(p):
                tests.append((count, rel))
            else:
                prod.append((count, rel))
    prod.sort(reverse=True)
    tests.sort(reverse=True)
    return prod, tests


def evaluate(prod: list[tuple[int, str]]) -> tuple[list[str], list[str]]:
    warnings: list[str] = []
    failures: list[str] = []
    for count, rel in prod:
        if count >= PROD_HARD_LIMIT:
            if rel in EXCEPTIONS:
                warnings.append(f"EXCEPTION {count:5d} {rel} ({EXCEPTIONS[rel]})")
            else:
                failures.append(f"FAIL>=1000 {count:5d} {rel}")
        elif count > PROD_SPLIT_LINES:
            if rel in EXCEPTIONS:
                warnings.append(f"EXCEPTION {count:5d} {rel} ({EXCEPTIONS[rel]})")
            else:
                failures.append(f"FAIL>500   {count:5d} {rel}")
        elif count > PROD_WARN_LINES:
            warnings.append(f"REVIEW>350 {count:5d} {rel}")
    return warnings, failures


def run_self_test() -> int:
    with tempfile.TemporaryDirectory() as tmp:
        root = pathlib.Path(tmp)
        sample_dir = root / "core" / "subdebt-core" / "src"
        test_dir = root / "core" / "subdebt-core" / "tests"
        gen_dir = root / "native" / "android" / "app" / "src" / "main" / "java" / "com" / "subdebt" / "core"
        sample_dir.mkdir(parents=True)
        test_dir.mkdir(parents=True)
        gen_dir.mkdir(parents=True)

        (sample_dir / "ok.rs").write_text("fn a() {}\n" * 200, encoding="utf-8")
        (sample_dir / "warn.rs").write_text("fn b() {}\n" * 360, encoding="utf-8")
        (sample_dir / "split.rs").write_text("fn c() {}\n" * 510, encoding="utf-8")
        (sample_dir / "huge.rs").write_text("fn d() {}\n" * 1005, encoding="utf-8")
        (test_dir / "big_test.rs").write_text("fn t() {}\n" * 1200, encoding="utf-8")
        (gen_dir / "generated.kt").write_text("val x = 1\n" * 2000, encoding="utf-8")

        prod, tests = scan_root(root)
        warnings, failures = evaluate(prod)
        assert len(prod) == 4, f"expected 4 prod files, got {len(prod)}"
        assert len(tests) == 1, f"expected 1 test file, got {len(tests)}"
        assert len(warnings) == 1 and "warn.rs" in warnings[0], warnings
        assert len(failures) == 2, failures
        assert any("split.rs" in f for f in failures)
        assert any("huge.rs" in f for f in failures)
        print("SELF_TEST_OK")
    return 0


def main() -> int:
    if "--self-test" in sys.argv:
        return run_self_test()

    root = pathlib.Path(".").resolve()
    prod, tests = scan_root(root)
    warnings, failures = evaluate(prod)

    print(f"PROD_FILES={len(prod)} TEST_FILES={len(tests)} MAX_PROD={prod[0][0] if prod else 0}")
    print("TOP_15_PROD:")
    for count, rel in prod[:15]:
        print(f"  {count:5d}  {rel}")
    if warnings:
        print("WARNINGS:")
        for w in warnings:
            print(f"  {w}")
    if failures:
        print("FAILURES:")
        for f in failures:
            print(f"  {f}")
        return 1
    print("SOURCE_SIZE_CHECK_PASSED")
    return 0


if __name__ == "__main__":
    sys.exit(main())
