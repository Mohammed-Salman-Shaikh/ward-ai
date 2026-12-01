final class Check {
  byte[] bytes(String text) {
    return text.getBytes();
  }

  String decode(byte[] data) {
    return new String(data);
  }

  String part(byte[] data) {
    return new String(data, 1, 2);
  }
}
