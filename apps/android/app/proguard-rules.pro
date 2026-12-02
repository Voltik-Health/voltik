# Retrofit + kotlinx.serialization ship their own rules in their jars.
# Keep the generated serializers of the API models (data/api/ApiModels.kt).
-keepclassmembers @kotlinx.serialization.Serializable class com.voltikhealth.app.data.api.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
