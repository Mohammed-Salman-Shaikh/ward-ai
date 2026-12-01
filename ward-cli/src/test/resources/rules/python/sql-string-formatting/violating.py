def percent(cursor, name):
    cursor.execute("select * from users where name = '%s'" % name)


def concat(cursor, name):
    cursor.execute("select * from users where name = '" + name + "'")


def fstring(cursor, name):
    cursor.execute(f"select * from users where name = '{name}'")


def method(cursor, name):
    cursor.execute("select * from users where name = '{}'".format(name))


def quoted_and_raw(cursor, connection, column, value):
    cursor.execute("SELECT %s FROM t WHERE x = '%s'" % (connection.ops.quote_name(column), value))


def quoted_then_raw(cursor, connection, column, value):
    cursor.execute("SELECT %s FROM t" % connection.ops.quote_name(column) + value)


def quote_of_another_object(cursor, helper, column):
    cursor.execute("SELECT %s FROM t" % helper.quote_name(column))


def joined_values(cursor, names):
    cursor.execute("SELECT 1 FROM t WHERE name IN (%s)" % ", ".join(names))


def format_with_raw(cursor, connection, column, value):
    cursor.execute("SELECT {} FROM t WHERE x = '{}'".format(connection.ops.quote_name(column), value))


def fstring_with_raw(cursor, connection, column, value):
    cursor.execute(f"SELECT {connection.ops.quote_name(column)} FROM t WHERE x = '{value}'")


def concatenation_with_raw(cursor, connection, column, value):
    cursor.execute("SELECT " + connection.ops.quote_name(column) + " FROM t WHERE x = " + value)

