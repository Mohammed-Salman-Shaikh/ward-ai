try:
    load()
except ValueError:
    raise

try:
    run()
except ValueError:
    log()
except KeyError:
    raise

try:
    run()
except Exception:
    raise
except KeyboardInterrupt:
    log()

try:
    run()
except KeyboardInterrupt:
    raise
except ValueError:
    log()

try:
    run()
except (KeyError, TypeError):
    raise
except ValueError:
    log()

try:
    run()
except KeyboardInterrupt:
    raise
except Exception:
    log()
