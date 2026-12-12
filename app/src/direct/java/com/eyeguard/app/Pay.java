package com.eyeguard.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

import com.eyeguard.app.data.Cloud;

import org.json.JSONObject;

/**
 * APK edition: pays with Razorpay (UPI, cards, net banking) on our secure payment page, a one-time
 * payment for the months chosen. The page sends the parent back to the app when it's done.
 */
public final class Pay {
    private Pay() {}

    public interface Err { void error(String message); }

    public static boolean viaPlay() { return false; }

    public static void buy(Activity a, JSONObject plan, Runnable done, Err err) {
        JSONObject x = new JSONObject();
        try { x.put("plan", plan.optString("id")); } catch (Exception ignored) {}
        Cloud.postAsync(a, "rzp/order", x, (r, e) -> {
            if (e != null) { err.error(e); return; }
            String url = Cloud.BASE.replace("/api/", "/pay") + "?o=" + Uri.encode(r.optString("orderId"))
                    + "&k=" + Uri.encode(r.optString("keyId")) + "&a=" + r.optInt("rupees") + "&m=" + r.optInt("months");
            try {
                a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception ex) {
                err.error(L.t("No browser found to open the payment page"));
            }
        });
    }

    /** Nothing to restore: Razorpay payments are added on the server straight away. */
    public static void restore(Activity a, Runnable done) {}

    public static void end() {}
}
