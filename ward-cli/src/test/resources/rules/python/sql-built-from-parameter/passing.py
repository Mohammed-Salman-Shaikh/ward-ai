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
