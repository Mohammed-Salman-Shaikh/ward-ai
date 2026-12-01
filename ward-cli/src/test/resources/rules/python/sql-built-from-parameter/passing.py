def bound(cursor, n):
    cursor.execute("SELECT generate_series(1, %s)", [n])


def bound_query(cursor, n):
    query = "SELECT generate_series(1, %s)"
    cursor.execute(query, [n])


def constant(cursor):
    cursor.execute(f"SELECT count(*) FROM users")


def converted(cursor, n):
    count = int(n)
    cursor.execute(f"SELECT generate_series(1, {count})")


def not_a_cursor(executor, n):
    executor.execute(f"echo {n}")


users_table = make_table()


def bound_statement(conn, name):
    conn.execute(users_table.insert().values(name=name))


def bound_text(conn, id_):
    conn.execute(text("SELECT * FROM t WHERE id = :id"), {"id": id_})


def bound_statement_of_parameter(conn, table, name):
    conn.execute(table.insert().values(name=name))


connection = get_connection()


def quoted_identifier(cursor, column):
    cursor.execute("SELECT %s FROM t" % connection.ops.quote_name(column))


def quoted_identifier_assigned(cursor, column):
    sql = "SELECT %s FROM t" % connection.ops.quote_name(column)
    cursor.execute(sql)


def quoted_identifiers(self, cursor, table, column):
    sql = "ALTER TABLE %s DROP COLUMN %s" % (
        self.quote_name(table),
        self.quote_name(column),
    )
    cursor.execute(sql)


def placeholders(cursor, ids):
    sql = "SELECT 1 FROM t WHERE id IN (%s)" % ", ".join(["%s"] * len(ids))
    cursor.execute(sql, ids)

