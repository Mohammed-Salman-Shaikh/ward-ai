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

  String decodeValue(String value) {
    return new String(java.util.Base64.getDecoder().decode(value));
  }
}
