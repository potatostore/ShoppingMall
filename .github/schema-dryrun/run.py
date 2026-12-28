"""[임시] 초안 마이그레이션을 MySQL 8.0 에서 한 문장씩 실행하고 ALGORITHM·시간을 기록. 머지하지 않음."""
import pathlib
import re
import subprocess
import sys
import time

ROOT = pathlib.Path(__file__).resolve().parent
V1 = ROOT.parent.parent / "backend/shopping-mall-api/src/main/resources/db/migration/V1__init.sql"
NOT_SUPPORTED = ("ERROR 1845", "ERROR 1846", "ERROR 1064", "ERROR 1800")


def mysql(db, sql, *extra):
    cmd = ["mysql", "-h127.0.0.1", "-uroot", "--default-character-set=utf8mb4", *extra, db]
    return subprocess.run(cmd, input=sql, capture_output=True, text=True, encoding="utf-8")


def must(db, sql, *extra):
    result = mysql(db, sql, *extra)
    if result.returncode != 0:
        print("FAILED:", sql[:500])
        print(result.stderr)
        sys.exit(1)
    return result.stdout


def statements(path):
    lines = [line for line in path.read_text(encoding="utf-8").splitlines()
             if not line.lstrip().startswith("--")]
    return [s.strip() for s in re.split(r";\s*\n", "\n".join(lines) + "\n") if s.strip()]


def variants(statement):
    head = statement.upper()
    if head.startswith("ALTER TABLE"):
        return [("INSTANT", statement + ", ALGORITHM=INSTANT"),
                ("INPLACE LOCK=NONE", statement + ", ALGORITHM=INPLACE, LOCK=NONE"),
                ("INPLACE", statement + ", ALGORITHM=INPLACE"),
                ("COPY (default)", statement)]
    if head.startswith("CREATE INDEX"):
        return [("INPLACE LOCK=NONE", statement + " ALGORITHM=INPLACE LOCK=NONE"),
                ("default", statement)]
    return [("-", statement)]


def version(path):
    return int(re.match(r"V(\d+)__", path.name).group(1))


def migrations(low, high):
    found = sorted((ROOT / "migration").glob("V*.sql"), key=version)
    return [p for p in found if low <= version(p) <= high]


def apply(db, low, high, report=False, stop_on_error=True):
    for path in migrations(low, high):
        total = 0.0
        for statement in statements(path):
            error = None
            for label, sql in variants(statement):
                started = time.perf_counter()
                result = mysql(db, sql + ";")
                elapsed = time.perf_counter() - started
                if result.returncode == 0:
                    total += elapsed
                    if report:
                        short = " ".join(statement.split())[:110]
                        print(f"TIMING | {path.name} | {label} | {elapsed:.2f}s | {short}")
                    error = None
                    break
                error = result.stderr.strip()
                if not error.startswith(NOT_SUPPORTED):
                    break
            if error:
                print(f"ERROR in {path.name}: {' '.join(statement.split())[:200]}\n  {error}")
                if stop_on_error:
                    sys.exit(1)
                return False
        print(f"APPLIED {path.name} ({total:.2f}s)")
    return True


def script(db, name, *extra):
    return must(db, (ROOT / "sql" / name).read_text(encoding="utf-8"), *extra)


def create(db):
    must("mysql", f"DROP DATABASE IF EXISTS {db}; CREATE DATABASE {db};")
    must(db, V1.read_text(encoding="utf-8"))


def show(title):
    print(f"\n========== {title} ==========", flush=True)


def small():
    show("A. 위반 데이터가 있는 V1 DB: 점검 조회")
    create("dirty")
    script("dirty", "seed_dirty.sql")
    print(script("dirty", "precheck.sql", "--table"))

    show("A-1. 정리하지 않고 적용하면 어디서 멈추는가")
    create("dirty_nofix")
    script("dirty_nofix", "seed_dirty.sql")
    apply("dirty_nofix", 2, 3)
    apply("dirty_nofix", 4, 4, stop_on_error=False)

    show("A-2. 정리 후 V2 ~ V10 (추가·채우기)")
    script("dirty", "cleanup.sql")
    print(script("dirty", "precheck.sql", "--table"))
    apply("dirty", 2, 10)
    print(script("dirty", "after_backfill.sql", "--table"))

    show("A-3. V11 (옛 컬럼 제거), V12")
    apply("dirty", 11, 12)

    show("B. 최종 스키마가 잘못된 값을 막는가")
    failed = 0
    cases = statements(ROOT / "sql" / "negative.sql")
    for statement in cases:
        result = mysql("dirty", statement + ";")
        blocked = result.returncode != 0
        failed += 0 if blocked else 1
        print(("BLOCKED " if blocked else "ALLOWED ") + " ".join(statement.split())[:100])
        if blocked:
            print("        " + result.stderr.strip()[:160])
    print(f"NEGATIVE total={len(cases)} allowed={failed}")

    show("C. 최종 스키마 (SHOW CREATE TABLE)")
    tables = must("dirty", "SHOW TABLES;", "-N").split()
    for table in tables:
        print(must("dirty", f"SHOW CREATE TABLE {table}\\G", "--raw"))

    show("D. information_schema 요약")
    print(script("dirty", "catalog.sql", "--table"))

    show("D-1. 되돌리기 SQL (V11 까지 적용한 뒤)")
    create("rb")
    script("rb", "seed_dirty.sql")
    script("rb", "cleanup.sql")
    apply("rb", 2, 11)
    script("rb", "rollback.sql")
    print("ROLLBACK OK")
    print(script("rb", "after_rollback.sql", "--table"))


def large():
    show("E. 큰 데이터 (주문 100만) V1")
    create("large")
    started = time.perf_counter()
    print(script("large", "seed_large.sql", "--table"))
    print(f"seed {time.perf_counter() - started:.0f}s")

    show("E-1. 점검 조회 시간")
    started = time.perf_counter()
    print(script("large", "precheck.sql", "--table"))
    print(f"TIMING | precheck.sql 전체 | {time.perf_counter() - started:.2f}s")

    show("E-2. 전환 시간")
    apply("large", 2, 12, report=True)

    show("F. EXPLAIN ANALYZE")
    print(script("large", "explain.sql", "--raw"))


if __name__ == "__main__":
    {"small": small, "large": large}[sys.argv[1]]()
