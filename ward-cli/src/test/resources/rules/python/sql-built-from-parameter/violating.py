def seq(cursor, n):
    cursor.execute(f"SELECT generate_series(1, {n})")


def triple(cursor, n):
    cursor.execute(
        f"""
        SELECT generate_series(1, {n})
        """
    )


def assigned(cursor, n):
    query = f"SELECT generate_series(1, {n})"
    cursor.execute(query)


def concatenated(cursor, n):
    query = "SELECT generate_series(1, " + str(n) + ")"
    cursor.execute(query)


def percent(self, table):
    self.cursor.execute("SELECT * FROM %s" % table)


def through_cursor_call(connection, column):
    connection.cursor().execute("SELECT {} FROM t".format(column))
