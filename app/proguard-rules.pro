# No reflection-based serialization is used (JSON is parsed with org.json),
# so the default optimize rules are enough.

# The built-in player's native code calls these by name (achievements.cpp).
-keep class app.deckard.player.RaBridge {
    public static void request(int, java.lang.String, java.lang.String);
    public static void event(int, int, java.lang.String, java.lang.String, java.lang.String, java.lang.String);
}
