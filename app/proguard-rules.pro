-keepattributes RuntimeVisibleAnnotations, InnerClasses, Signature, EnclosingMethod

-keep class ** implements androidx.navigation3.runtime.NavKey {
    public static final ** INSTANCE;
    static **$Companion Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-if class ** implements androidx.navigation3.runtime.NavKey
-keep class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if class ** implements androidx.navigation3.runtime.NavKey
-keep class <1>$$serializer {
    public static final <1>$$serializer INSTANCE;
}

-if @kotlinx.serialization.Serializable class ludo.app.**
-keep class <1> {
    public static final ** INSTANCE;
    static <1>$Companion Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ludo.app.**
-keep class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ludo.app.**
-keep class <1>$$serializer {
    public static final <1>$$serializer INSTANCE;
}

-keep enum ludo.app.model.AnimationSpeed { *; }
-keep enum ludo.app.model.BoardTheme { *; }
-keep enum ludo.app.model.AvatarStyle { *; }
-keep enum ludo.app.model.LudoColor { *; }
-keep enum ludo.app.model.BotDifficulty { *; }
-keep enum ludo.app.model.MatchMode { *; }
-keep enum ludo.engine.GamePhase { *; }
-keep enum ludo.engine.ThreeSixesPolicy { *; }
-keep enum ludo.engine.BlockadePolicy { *; }
-keep enum ludo.engine.EndCondition { *; }
