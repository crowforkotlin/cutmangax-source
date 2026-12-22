"""Run the production v4 -> v6 SQL against an isolated SQLite database."""
from pathlib import Path
import re
import sqlite3
import unittest


class ReadingMigration(unittest.TestCase):
    def test_account_scope_and_path(self):
        source = next((Path(__file__).resolve().parents[1] / "lib_mangax/src/main").rglob("MangaXDatabase.kt"))
        sql = source.read_text(encoding="utf8").split("internal val migration4To5 =")[1].split("val appMangaXDatabase")[0]
        statements = re.findall(r'db\.execSQL\(\s*(?:"""(.*?)"""|"([^"]+)")', sql, re.S)
        db = sqlite3.connect(":memory:")
        db.executescript("""
            CREATE TABLE copymanga_book_chapter_table (
                book_uuid TEXT PRIMARY KEY, book_name TEXT, book_type INTEGER, chapter_name TEXT,
                chapter_uuid TEXT, chapter_next_uuid TEXT, chapter_prev_uuid TEXT, update_at INTEGER);
            CREATE TABLE copymanga_comic_reader_table (account TEXT, comic_uuid TEXT, chapter_uuid TEXT);
            INSERT INTO copymanga_book_chapter_table VALUES
                ('a','A',1,'one','x',NULL,NULL,10),
                ('b','B',1,'two','y',NULL,NULL,20),
                ('c','C',2,'three','z',NULL,NULL,30);
            INSERT INTO copymanga_comic_reader_table VALUES
                ('user','a','x'), ('user','b','y'), ('other','b','y'), ('other','c','z');
        """)
        with db:
            for block, line in statements:
                db.execute(block or line)
        rows = db.execute("SELECT account, chapter_name, update_at, path_word FROM copymanga_book_chapter_table ORDER BY book_uuid")
        self.assertEqual(rows.fetchall(), [("user", "one", 10, None), ("", "two", 20, None), ("", "three", 30, None)])
        db.close()


if __name__ == "__main__":
    unittest.main()
