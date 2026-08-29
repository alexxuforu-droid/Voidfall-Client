package com.voidclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.text.Text;

import java.util.Base64;

/**
 * PH10 10.5 - Config Cloud
 * Export/import config as base64 voidfall:// link
 */
public class ConfigCloud {

    private static ConfigCloud instance;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    private ConfigCloud() {}

    public static ConfigCloud getInstance() {
        if (instance == null) instance = new ConfigCloud();
        return instance;
    }

    /**
     * Export current config to a voidfall:// base64 link
     */
    public String exportConfig() {
        try {
            VoidConfig config = VoidConfig.getInstance();
            String json = gson.toJson(config);
            String base64 = Base64.getEncoder().encodeToString(json.getBytes());
            return "voidfall://config/" + base64;
        } catch (Exception e) {
            return "voidfall://config/error";
        }
    }

    /**
     * Import config from a voidfall:// base64 link
     */
    public boolean importConfig(String link) {
        if (link == null || !link.startsWith("voidfall://config/")) {
            return false;
        }
        try {
            String base64 = link.substring("voidfall://config/".length());
            String json = new String(Base64.getDecoder().decode(base64));
            VoidConfig config = gson.fromJson(json, VoidConfig.class);
            if (config != null) {
                config.save();
                return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Get shareable text for chat
     */
    public String getShareText() {
        return "Shared Voidfall config: " + exportConfig();
    }
}