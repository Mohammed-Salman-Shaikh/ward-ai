import java.util.List;

class Passing {
  List<String> names;
  String text;
  java.util.Map<String, String> map;
}

record Req(@Size(max = Other.MAX) String code) {
  static final int MAX = 10;

  int twice() {
    return MAX * 2;
  }
}
