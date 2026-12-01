def bound(cursor, name):
    cursor.execute("select * from users where name = %s", (name,))


def constant(cursor):
    cursor.execute("select count(*) from users")


def plain(cursor):
    cursor.execute(f"select count(*) from users")


def quoted_identifier(cursor, connection, column):
    cursor.execute("SELECT %s FROM t" % connection.ops.quote_name(column))


def quoted_identifiers(self, cursor, table, column):
    cursor.execute("ALTER TABLE %s DROP COLUMN %s" % (self.quote_name(table), self.quote_name(column)))


def quoted_with_parameters(cursor, connection, column, value):
    cursor.execute("SELECT %s FROM t WHERE x = %%s" % connection.ops.quote_name(column), [value])


def quoted_format(cursor, schema_editor, column):
    cursor.execute("SELECT {} FROM t".format(schema_editor.quote_name(column)))


def quoted_fstring(cursor, connection, column):
    cursor.execute(f"SELECT {connection.ops.quote_name(column)} FROM t")


def quoted_concatenation(cursor, connection, column):
    cursor.execute("SELECT " + connection.ops.quote_name(column) + " FROM t")


def placeholders(cursor, ids):
    cursor.execute("SELECT 1 FROM t WHERE id IN (%s)" % ", ".join(["%s"] * len(ids)), ids)



quote = connection.ops.quote_name
editor_quote = schema_editor.quote_name


def aliased_percent(cursor, column):
    cursor.execute("SELECT %s FROM t" % quote(column))


def aliased_tuple(cursor, table, column):
    cursor.execute("ALTER TABLE %s DROP COLUMN %s" % (quote(table), quote(column)))


def aliased_format(cursor, column):
    cursor.execute("SELECT {} FROM t".format(editor_quote(column)))


def aliased_fstring(cursor, column):
    cursor.execute(f"SELECT {quote(column)} FROM t")


def aliased_concatenation(cursor, column):
    cursor.execute("SELECT " + quote(column) + " FROM t")
