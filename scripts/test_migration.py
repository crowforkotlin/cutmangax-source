"""使用隔离数据库验证阅读记录迁移及历史查询。"""
from pathlib import Path
import json
import re
import sqlite3
import unittest

ROOT = Path(__file__).resolve().parents[1]
DATABASE = ROOT / "lib_mangax/src/main/kotlin/com/crow/mangax/database"


def migration_statements():
    source = (DATABASE / "MangaXDatabase.kt").read_text(encoding="utf8")
    source = source.split("internal val migration4To5 =")[1].split("val appMangaXDatabase")[0]
    literal = r'(?:""".*?"""|"[^"]*")'
    calls = re.findall(r'db\.execSQL\(\s*(' + literal + r'(?:\.trimIndent\(\)|\s*\+\s*"[^"]*")*)\s*,?\s*\)', source, re.S)
    for call in calls:
        parts = re.findall(r'"""(.*?)"""|"([^"]*)"', call, re.S)
        yield "".join(block or line for block, line in parts)


def dao_query(filename, method):
    source = (DATABASE / "dao" / filename).read_text(encoding="utf8")
    prefix = source.split("fun " + method + "(")[0]
    return prefix.rsplit('"""', 2)[1]


def create_reader(db):
    schema = json.loads((ROOT / "lib_mangax/schemas/com.crow.mangax.database.MangaXDatabase/6.json").read_text(encoding="utf8"))
    reader = next(e for e in schema["database"]["entities"] if e["tableName"] == "copymanga_comic_reader_table")
    for sql in [reader["createSql"], *(index["createSql"] for index in reader["indices"])]:
        db.execute(sql.replace("${TABLE_NAME}", reader["tableName"]))


class ReadingMigration(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)
        create_reader(self.db)
        self.db.executescript("""
            CREATE TABLE copymanga_book_chapter_table (
                book_uuid TEXT NOT NULL PRIMARY KEY, book_name TEXT NOT NULL, book_type INTEGER NOT NULL,
                chapter_name TEXT NOT NULL, chapter_uuid TEXT NOT NULL, chapter_next_uuid TEXT,
                chapter_prev_uuid TEXT, update_at INTEGER NOT NULL);
            INSERT INTO copymanga_book_chapter_table VALUES
                ('a','A',1,'one','x',NULL,NULL,10),
                ('b','B',1,'two','y',NULL,NULL,20),
                ('c','C',2,'three','z',NULL,NULL,30);
            INSERT INTO copymanga_comic_reader_table VALUES
                ('user','a','x',1,4,12,10,1), ('user','b','y',1,2,0,20,1),
                ('other','b','y',1,3,0,20,1), ('other','c','z',1,5,0,30,1);
        """)
        statements = list(migration_statements())
        self.assertEqual(len(statements), 7)
        with self.db:
            for statement in statements:
                self.db.execute(statement)

    def test_account_scope_and_path(self):
        rows = self.db.execute(
            "SELECT account, chapter_name, update_at, path_word FROM copymanga_book_chapter_table ORDER BY book_uuid"
        ).fetchall()
        self.assertEqual(rows, [("user", "one", 10, None), ("", "two", 20, None), ("", "three", 30, None)])
        self.assertEqual(self.db.execute("SELECT COUNT(*) FROM copymanga_comic_reader_table").fetchone()[0], 4)

    def test_history_projection_and_query_plans(self):
        # 同账号、同类型才关联，章已变化时不显示旧章名。
        self.db.executemany(
            "INSERT INTO copymanga_book_chapter_table VALUES (?,?,?,?,?,?,?,?,?,?)",
            [
                ("b", "Other B", 1, "different", "new", None, None, 40, "user", "path"),
                ("b", "Novel B", 2, "novel", "n", None, None, 50, "user", None),
                ("a", "Other A", 1, "private", "x", None, None, 60, "other", "private"),
            ],
        )
        comic = dao_query("MangaXComicDao.kt", "comicHistory")
        novel = dao_query("MangaXChapterDao.kt", "historyByType")
        recent = dao_query("MangaXChapterDao.kt", "observeLatest")
        args = {"account": "user", "bookType": 1}
        self.assertEqual(
            self.db.execute(comic, args).fetchall(),
            [("b", "Other B", "path", "", 2, 20), ("a", "A", None, "one", 4, 10)],
        )
        self.assertEqual(self.db.execute(novel, {"account": "user", "bookType": 2}).fetchall(),
                         [("b", "Novel B", "novel", None, 50)])
        for query in (comic, novel, recent):
            plan = " ".join(row[3] for row in self.db.execute("EXPLAIN QUERY PLAN " + query, args))
            self.assertNotIn("USE TEMP B-TREE FOR ORDER BY", plan)
        self.db.execute("SAVEPOINT without_time_indexes")
        self.db.execute("DROP INDEX index_copymanga_book_chapter_table_account_book_type_update_at_book_uuid")
        self.db.execute("DROP INDEX index_copymanga_comic_reader_table_account_update_at_comic_uuid")
        for query in (comic, novel, recent):
            # 改变语句文本，避免复用建索引时缓存的查询计划。
            plan = " ".join(row[3] for row in self.db.execute("EXPLAIN QUERY PLAN " + query + " /* no index */", args))
            self.assertIn("USE TEMP B-TREE FOR ORDER BY", plan)
        self.db.execute("ROLLBACK TO without_time_indexes")
        self.db.execute("RELEASE without_time_indexes")
        for table, expected in (
            ("copymanga_book_chapter_table", ["account", "book_type", "update_at", "book_uuid"]),
            ("copymanga_comic_reader_table", ["account", "update_at", "comic_uuid"]),
        ):
            indexes = self.db.execute("PRAGMA index_list(" + table + ")").fetchall()
            found = False
            for index in indexes:
                escaped = index[1].replace("'", "''")
                columns = self.db.execute("PRAGMA index_xinfo('" + escaped + "')").fetchall()
                keys = [(column[2], column[3]) for column in columns if column[5]]
                if keys == [(name, int(name == "update_at")) for name in expected]:
                    found = True
            self.assertTrue(found, table)

    def test_history_matches_previous_mapping(self):
        self.db.executemany(
            "INSERT INTO copymanga_comic_reader_table VALUES (?,?,?,?,?,?,?,?)",
            [("user", "missing", "x", 1, 8, 0, 20, 1), ("user", "c", "z", 1, 2, 0, 20, 1)],
        )
        self.db.execute(
            "INSERT INTO copymanga_book_chapter_table VALUES (?,?,?,?,?,?,?,?,?,?)",
            ("a", "Novel A", 2, "novel chapter", "n", None, None, 10, "user", "novel-path"),
        )
        chapters = {
            row[0]: row[1:]
            for row in self.db.execute(
                "SELECT book_uuid, book_name, chapter_name, chapter_uuid, path_word "
                "FROM copymanga_book_chapter_table WHERE account = ? AND book_type = 1",
                ("user",),
            )
        }
        expected = []
        for uuid, chapter, page, updated in self.db.execute(
            "SELECT comic_uuid, chapter_uuid, chapter_page_position, update_at "
            "FROM copymanga_comic_reader_table WHERE account = ? ORDER BY update_at DESC, comic_uuid",
            ("user",),
        ):
            book, name, chapter_uuid, path = chapters.get(uuid, (None, "", None, None))
            expected.append((uuid, book, path, name if chapter_uuid == chapter else "", page, updated))
        query = dao_query("MangaXComicDao.kt", "comicHistory")
        self.assertEqual(self.db.execute(query, {"account": "user", "bookType": 1}).fetchall(), expected)


if __name__ == "__main__":
    unittest.main()
