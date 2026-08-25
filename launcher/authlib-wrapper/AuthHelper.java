import com.mojang.authlib.Agent;
import com.mojang.authlib.UserAuthentication;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import com.mojang.authlib.yggdrasil.YggdrasilUserAuthentication;

import java.net.Proxy;

/**
 * Authlib wrapper (longtermgoal §2) — 30 lines, uses Minecraft's own authlib.
 * Build: javac -cp authlib.jar AuthHelper.java && jar cfe authlib-wrapper.jar AuthHelper AuthHelper.class
 * Env: VF_EMAIL / VF_PASS (never argv, keeps tokens out of process listings).
 * stdout: uuid|username|accessToken
 */
public class AuthHelper {
    public static void main(String[] args) throws Exception {
        String email = System.getenv("VF_EMAIL");
        String pass = System.getenv("VF_PASS");
        if (email == null || pass == null) {
            System.err.println("set VF_EMAIL / VF_PASS");
            System.exit(2);
        }
        YggdrasilAuthenticationService service =
            new YggdrasilAuthenticationService(Proxy.NO_PROXY, "voidfall-launcher");
        UserAuthentication auth = service.createUserAuthentication(Agent.MINECRAFT);
        auth.setUsername(email);
        auth.setPassword(pass);
        auth.logIn();
        var profile = auth.getSelectedProfile();
        System.out.println(profile.getId() + "|" + profile.getName() + "|" + auth.getAuthenticatedToken());
    }
}
