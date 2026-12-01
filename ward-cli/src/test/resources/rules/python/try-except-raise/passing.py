try:
    load()
except ValueError:
    print("failed")
    raise

try:
    run()
except KeyboardInterrupt:
    raise
except BaseException:
    log()

try:
    run()
except KeyboardInterrupt:
    raise
except:
    log()

try:
    run()
except (KeyboardInterrupt, SystemExit):
    raise
except BaseException:
    log()

try:
    run()
except FileNotFoundError:
    raise
except OSError as error:
    log(error)

try:
    run()
except KeyError:
    raise
except ValueError:
    log()
except Exception:
    log()

try:
    run()
except CustomError:
    raise
except:
    log()
