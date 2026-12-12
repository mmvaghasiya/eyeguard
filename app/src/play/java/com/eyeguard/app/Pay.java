package com.eyeguard.app;

import android.app.Activity;
import android.content.Context;

import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.eyeguard.app.data.Cloud;

import org.json.JSONObject;

import java.util.Collections;
import java.util.List;

/**
 * Google Play edition: subscriptions through Google Play Billing (Play's rules for Play installs).
 * Every purchase is checked by our server with Google before the time is added, and the server
 * acknowledges it with Google.
 */
public final class Pay {
    private Pay() {}

    public interface Err { void error(String message); }

    private static BillingClient client;
    private static Runnable pendingDone;
    private static Err pendingErr;
    private static Context appCtx;

    public static boolean viaPlay() { return true; }

    private static final PurchasesUpdatedListener LISTENER = (result, purchases) -> {
        if (result.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (Purchase p : purchases) verify(p, pendingDone, pendingErr);
        } else if (result.getResponseCode() == BillingClient.BillingResponseCode.USER_CANCELED) {
            // nothing to do
        } else if (pendingErr != null) {
            pendingErr.error(L.t("Google Play could not complete the payment. Please try again."));
        }
    };

    private static void connect(Context c, Runnable ready, Err err) {
        appCtx = c.getApplicationContext();
        if (client == null) {
            client = BillingClient.newBuilder(appCtx)
                    .setListener(LISTENER)
                    .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                    .enableAutoServiceReconnection()
                    .build();
        }
        if (client.isReady()) { ready.run(); return; }
        client.startConnection(new BillingClientStateListener() {
            @Override public void onBillingSetupFinished(BillingResult r) {
                if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) ready.run();
                else if (err != null) err.error(L.t("Google Play Store is not available on this phone."));
            }
            @Override public void onBillingServiceDisconnected() {}
        });
    }

    public static void buy(Activity a, JSONObject plan, Runnable done, Err err) {
        pendingDone = done;
        pendingErr = err;
        String productId = plan.optString("play");
        connect(a, () -> {
            QueryProductDetailsParams q = QueryProductDetailsParams.newBuilder().setProductList(Collections.singletonList(
                    QueryProductDetailsParams.Product.newBuilder().setProductId(productId)
                            .setProductType(BillingClient.ProductType.SUBS).build())).build();
            client.queryProductDetailsAsync(q, (r, res) -> {
                List<ProductDetails> list = res == null ? null : res.getProductDetailsList();
                if (r.getResponseCode() != BillingClient.BillingResponseCode.OK || list == null || list.isEmpty()) {
                    a.runOnUiThread(() -> err.error(L.t("This plan is not available yet. Please try again later.")));
                    return;
                }
                ProductDetails pd = list.get(0);
                List<ProductDetails.SubscriptionOfferDetails> offers = pd.getSubscriptionOfferDetails();
                if (offers == null || offers.isEmpty()) {
                    a.runOnUiThread(() -> err.error(L.t("This plan is not available yet. Please try again later.")));
                    return;
                }
                BillingFlowParams.ProductDetailsParams pp = BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(pd).setOfferToken(offers.get(0).getOfferToken()).build();
                BillingFlowParams fp = BillingFlowParams.newBuilder()
                        .setProductDetailsParamsList(Collections.singletonList(pp))
                        .setObfuscatedAccountId(Cloud.deviceId(a).replace("-", "").substring(0, 32))
                        .build();
                a.runOnUiThread(() -> client.launchBillingFlow(a, fp));
            });
        }, err);
    }

    /** Finds subscriptions already bought on this Google account (new phone, reinstall) and adds them. */
    public static void restore(Activity a, Runnable done) {
        connect(a, () -> client.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build(),
                (r, purchases) -> {
                    if (r.getResponseCode() != BillingClient.BillingResponseCode.OK || purchases == null) return;
                    String last = a.getSharedPreferences("eyeguard_cloud", Context.MODE_PRIVATE).getString("playToken", "");
                    for (Purchase p : purchases)
                        if (p.getPurchaseState() == Purchase.PurchaseState.PURCHASED && (!p.isAcknowledged() || !p.getPurchaseToken().equals(last)))
                            verify(p, done, null);
                }), null);
    }

    private static void verify(Purchase p, Runnable done, Err err) {
        if (p.getPurchaseState() != Purchase.PurchaseState.PURCHASED) {
            if (err != null && p.getPurchaseState() == Purchase.PurchaseState.PENDING)
                err.error(L.t("Payment is pending. Protection will be extended as soon as Google confirms it."));
            return;
        }
        JSONObject x = new JSONObject();
        try {
            x.put("purchaseToken", p.getPurchaseToken());
            x.put("productId", p.getProducts().isEmpty() ? "" : p.getProducts().get(0));
        } catch (Exception ignored) {}
        Cloud.postAsync(appCtx, "play/verify", x, (r, e) -> {
            if (e == null) {
                appCtx.getSharedPreferences("eyeguard_cloud", Context.MODE_PRIVATE).edit().putString("playToken", p.getPurchaseToken()).apply();
                if (done != null) done.run();
            } else if (err != null) err.error(e);
        });
    }

    public static void end() {}
}
