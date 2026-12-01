def f(flag):
    if flag:
        result = 1
    return result


def local_abort(a):
    if a:
        z = 1
    else:
        abort(404)
    return z


def returns_none(msg) -> None:
    print(msg)


def uses_returning_function(kind):
    if kind == 1:
        value = 1
    else:
        returns_none("bad kind")
    return value


def uses_assert_condition(kind, other):
    if kind == 1:
        value = 1
    else:
        assert other
    return value


def uses_unknown_callee(kind):
    if kind == 1:
        value = 1
    else:
        unknown_fail("bad kind")
    return value


def capture_on_one_branch(value):
    match value:
        case [first]:
            pass
        case _:
            pass
    return first
