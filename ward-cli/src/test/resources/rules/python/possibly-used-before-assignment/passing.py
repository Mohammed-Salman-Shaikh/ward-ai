def f(flag):
    if flag:
        result = 1
    else:
        result = 2
    return result
try:
    import json
except ImportError:
    json = None
print(json)


from flask import abort
import sys


def view(a, b):
    if a:
        x = 1
    elif b:
        x = 2
    else:
        abort(404)
    return x


def stop(a):
    if a:
        y = 1
    else:
        sys.exit(1)
    return y


import os
import typing as t
from typing import Never, NoReturn


def bail(msg) -> NoReturn:
    raise RuntimeError(msg)


def bail_never(msg) -> Never:
    raise RuntimeError(msg)


def bail_qualified(msg) -> t.NoReturn:
    raise RuntimeError(msg)


def uses_local_no_return(kind):
    if kind == 1:
        value = 1
    else:
        bail("bad kind")
    return value


def uses_never(kind):
    if kind == 1:
        value = 1
    else:
        bail_never("bad kind")
    return value


def uses_qualified(kind):
    if kind == 1:
        value = 1
    else:
        bail_qualified("bad kind")
    return value


def uses_os_exit(kind):
    if kind == 1:
        value = 1
    else:
        os._exit(2)
    return value


def uses_assert_false(kind):
    if kind == 1:
        value = 1
    else:
        assert False, "bad kind"
    return value


def uses_assert_zero(kind):
    if kind == 1:
        value = 1
    else:
        assert 0
    return value


import ast
import enum


class Shade(enum.Enum):
    RED = 1


def dotted_class_pattern(nodes):
    for node in nodes:
        match node:
            case ast.Expr(value=ast.Constant()):
                pass
            case _:
                break
    if isinstance(nodes, ast.Module):
        pass


def dotted_value_pattern(shade):
    match shade:
        case Shade.RED:
            pass
        case _:
            return
    return Shade.RED


class Point:
    pass


def capture_branches(value):
    match value:
        case Point(x=px) as whole:
            return px, whole
        case [first, *rest]:
            return first, rest
        case {"key": item}:
            return item
        case other:
            return other
