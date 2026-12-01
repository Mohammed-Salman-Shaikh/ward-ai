final class T {
  int run(boolean c, String s) {
    int x = c ? null : 1;
    long a = (c ? null : 1L);
    long b = (long) (c ? 1L : null);
    long d = s.isEmpty() ? null : 2L;
    final int e = c ? 1 : null;
    return x;
  }
}
