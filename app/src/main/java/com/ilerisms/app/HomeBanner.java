package com.ilerisms.app;

import android.app.Activity;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

/** Native slot outside the WebView. No URL or customer data is sent to the ad request. */
public final class HomeBanner extends LinearLayout {
    private final Activity host;
    private final ConsentInformation consent;
    private final Button privacy;
    private final FrameLayout slot;
    private AdView banner;
    private boolean active, home, initialized, starting, pending = true, closed;
    private int widthDp;

    public HomeBanner(Activity activity) {
        super(activity);
        host = activity;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        consent = UserMessagingPlatform.getConsentInformation(host);
        privacy = new Button(host, null, android.R.attr.borderlessButtonStyle);
        privacy.setText("Reklam tercihleri");
        privacy.setTextColor(0xFFFFFFFF);
        privacy.setBackgroundColor(0xFF243344);
        privacy.setVisibility(GONE);
        privacy.setOnClickListener(v -> {
            if (pending || !valid()) return;
            pending = true;
            releaseAd();
            UserMessagingPlatform.showPrivacyOptionsForm(host, error -> {
                if (valid() && error != null) Toast.makeText(host, "Tercihler şu anda açılamıyor.", Toast.LENGTH_SHORT).show();
                consentReady();
            });
        });
        addView(privacy, new LayoutParams(-1, -2));
        slot = new FrameLayout(host);
        slot.setVisibility(GONE);
        slot.setPadding(0, Math.round(12 * getResources().getDisplayMetrics().density), 0, 0);
        addView(slot, new LayoutParams(-1, -2));
        addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            int w = (int)((r-l) / getResources().getDisplayMetrics().density);
            if (w != widthDp) { widthDp = w; releaseAd(); post(this::update); }
        });
    }

    public void start() {
        consent.requestConsentInfoUpdate(host, new ConsentRequestParameters.Builder().build(),
            () -> { if (valid()) UserMessagingPlatform.loadAndShowConsentFormIfRequired(host, error -> consentReady()); },
            error -> consentReady());
    }

    private boolean valid() { return !closed && !host.isDestroyed() && !host.isFinishing(); }

    private void consentReady() {
        if (!valid()) return;
        pending = false;
        privacy.setVisibility(consent.getPrivacyOptionsRequirementStatus()
                == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED ? VISIBLE : GONE);
        update();
    }

    public void page(String url) {
        Uri u = Uri.parse(url == null ? "" : url);
        String path = u.getPath();
        home = "https".equals(u.getScheme()) && ("www.ilerisms.com".equals(u.getHost()) || "ilerisms.com".equals(u.getHost()))
                && (path == null || path.isEmpty() || "/".equals(path))
                && u.getFragment() == null && (u.getQuery() == null || "app=1".equals(u.getQuery()));
        update();
    }

    public void resumeAds() { active = true; update(); }
    public void pauseAds() { active = false; if (banner != null) banner.pause(); }
    public void close() { closed = true; releaseAd(); }

    private void releaseAd() {
        AdView old = banner;
        banner = null;
        slot.setVisibility(GONE);
        slot.removeAllViews();
        if (old != null) old.destroy();
    }

    private void update() {
        if (!valid()) return;
        if (!home || pending || !consent.canRequestAds() || widthDp < 320
                || getResources().getConfiguration().screenHeightDp < 480) {
            releaseAd();
            return;
        }
        if (!active) return;
        if (!initialized) {
            if (starting) return;
            starting = true;
            MobileAds.initialize(host, result -> host.runOnUiThread(() -> {
                initialized = true;
                update();
            }));
            return;
        }
        if (banner != null) { banner.resume(); return; }
        final AdView current = new AdView(host);
        banner = current;
        current.setAdUnitId(BuildConfig.BANNER_ID);
        current.setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(host, widthDp));
        current.setAdListener(new AdListener() {
            @Override public void onAdLoaded() {
                if (banner == current && valid() && home && consent.canRequestAds()) slot.setVisibility(VISIBLE);
            }
            @Override public void onAdFailedToLoad(LoadAdError error) {
                if (banner == current) releaseAd();
            }
        });
        slot.addView(current, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        current.loadAd(new AdRequest.Builder().build());
    }
}
