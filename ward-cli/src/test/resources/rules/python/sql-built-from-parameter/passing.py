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
