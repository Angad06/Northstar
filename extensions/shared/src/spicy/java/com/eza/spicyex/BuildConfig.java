package com.eza.spicyex;

/** Build constants matching spicy-ex 2.6.0, adapted for Northstar Morphe integration. */
public final class BuildConfig {
    public static final boolean DEBUG = false;
    public static final String APPLICATION_ID = "com.spotify.music";
    public static final String BUILD_TYPE = "release";
    public static final int VERSION_CODE = 1290;
    public static final String VERSION_NAME = "2.6.0-northstar";
    public static final String MODULE_SOURCE_SHA256 = "northstar-spicyex-integrated";
    public static final String DIAGNOSTIC_INTAKE_URL = "https://reports.eza.dpdns.org/v1/reports";
    public static final String LANGUAGE_MODEL_PACK_URL =
            "https://github.com/amarinne/spicy-ex/releases/download/v2/spicyex-language-models-v2.zip";
    public static final String LANGUAGE_MODEL_PACK_SHA256 =
            "05559ca728078eada8d60d525c041647e5bcc33db64ef900ad813f746881e8b2";

    private BuildConfig() {
    }
}
