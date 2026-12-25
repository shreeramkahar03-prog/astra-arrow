package com.astraarrow.vortex;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;

public class MainActivity extends Activity {
    private WebView webView;
    private FrameLayout bannerWrap;
    private AdView bannerView;
    private InterstitialAd interstitialAd;
    private RewardedAd rewardedAd;
    private boolean loadingInterstitial = false;
    private boolean loadingRewarded = false;
    private boolean bannerHiddenByUser = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private String sdkState = "INIT";
    private String bannerState = "WAIT";
    private String intState = "WAIT";
    private String rewState = "WAIT";

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setBackgroundColor(Color.parseColor("#020617"));

        RelativeLayout root = new RelativeLayout(this);
        root.setBackgroundColor(Color.parseColor("#020617"));

        // Fixed bottom 54dp Banner container pinned safely above bottom edge
        bannerWrap = new FrameLayout(this);
        bannerWrap.setId(View.generateViewId());
        bannerWrap.setBackgroundColor(Color.parseColor("#0b1220"));
        RelativeLayout.LayoutParams wrapParams = new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        wrapParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
        root.addView(bannerWrap, wrapParams);

        // Subtle placeholder label behind AdView so user can see banner slot
        TextView slotLabel = new TextView(this);
        slotLabel.setText("Ad Space (loading...)");
        slotLabel.setTextColor(Color.parseColor("#64748b"));
        slotLabel.setTextSize(11);
        slotLabel.setGravity(Gravity.CENTER);
        bannerWrap.addView(slotLabel, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bannerView = new AdView(this);
        bannerView.setAdSize(AdSize.BANNER);
        bannerView.setAdUnitId(BuildConfig.BANNER_AD_UNIT_ID);
        bannerView.setAdListener(new AdListener() {
            @Override
            public void onAdLoaded() {
                bannerState = "LOADED";
                slotLabel.setVisibility(View.GONE);
                if (!bannerHiddenByUser) {
                    bannerView.setVisibility(View.VISIBLE);
                    bannerWrap.requestLayout();
                }
            }
            @Override
            public void onAdFailedToLoad(LoadAdError err) {
                bannerState = "ERR " + err.getCode() + ": " + shortMsg(err.getMessage());
                slotLabel.setText("Banner " + bannerState);
                handler.postDelayed(() -> {
                    if (bannerView != null && !bannerHiddenByUser) {
                        bannerView.loadAd(new AdRequest.Builder().build());
                    }
                }, 12000);
            }
        });
        FrameLayout.LayoutParams bvParams = new FrameLayout.LayoutParams(
            dp(320), dp(50), Gravity.CENTER);
        bannerWrap.addView(bannerView, bvParams);

        // Policy-safe close (✕) button on far right edge, separated cleanly from the 320x50dp AdView
        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setTextColor(Color.parseColor("#e2e8f0"));
        closeBtn.setTextSize(14);
        closeBtn.setGravity(Gravity.CENTER);
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setShape(GradientDrawable.OVAL);
        btnBg.setColor(Color.parseColor("#1e293b"));
        btnBg.setStroke(dp(1), Color.parseColor("#475569"));
        closeBtn.setBackground(btnBg);
        closeBtn.setOnClickListener(v -> setBannerVisibleInternal(false, true));
        FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(
            dp(34), dp(34), Gravity.END | Gravity.CENTER_VERTICAL);
        closeParams.setMargins(0, 0, dp(10), 0);
        bannerWrap.addView(closeBtn, closeParams);

        // WebView sits cleanly ABOVE the 54dp banner container (expands fullscreen when banner hidden!)
        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#020617"));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setVerticalScrollBarEnabled(false);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);

        webView.addJavascriptInterface(new AdBridge(), "AstraAds");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        webView.loadUrl("file:///android_asset/www/index.html");

        RelativeLayout.LayoutParams webParams = new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        webParams.addRule(RelativeLayout.ABOVE, bannerWrap.getId());
        root.addView(webView, webParams);

        setContentView(root);
        enableImmersiveMode();

        MobileAds.initialize(this, status -> runOnUiThread(() -> {
            sdkState = "OK";
            if (bannerView != null) bannerView.loadAd(new AdRequest.Builder().build());
            loadInterstitial();
            loadRewarded();
        }));
    }

    private void setBannerVisibleInternal(boolean visible, boolean showToast) {
        runOnUiThread(() -> {
            bannerHiddenByUser = !visible;
            if (bannerWrap != null) {
                bannerWrap.setVisibility(visible ? View.VISIBLE : View.GONE);
            }
            if (bannerView != null) {
                if (visible) {
                    bannerView.resume();
                    bannerView.setVisibility(View.VISIBLE);
                    if (!"LOADED".equals(bannerState)) {
                        bannerView.loadAd(new AdRequest.Builder().build());
                    }
                } else {
                    bannerView.pause();
                }
            }
            if (showToast) {
                toast(visible ? "Banner ad shown" : "Banner hidden — Armory se wapas ON kar sakte hain");
            }
        });
    }

    private String shortMsg(String m) {
        if (m == null) return "Unknown";
        return m.length() > 42 ? m.substring(0, 42) + "..." : m;
    }

    private void toast(String msg) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show());
    }

    private void loadInterstitial() {
        if (loadingInterstitial || interstitialAd != null) return;
        loadingInterstitial = true;
        intState = "LOADING";
        InterstitialAd.load(this, BuildConfig.INTERSTITIAL_AD_UNIT_ID, new AdRequest.Builder().build(),
            new InterstitialAdLoadCallback() {
                @Override
                public void onAdLoaded(InterstitialAd ad) {
                    loadingInterstitial = false;
                    interstitialAd = ad;
                    intState = "READY";
                }
                @Override
                public void onAdFailedToLoad(LoadAdError err) {
                    loadingInterstitial = false;
                    interstitialAd = null;
                    intState = "ERR " + err.getCode() + ": " + shortMsg(err.getMessage());
                    handler.postDelayed(MainActivity.this::loadInterstitial, 12000);
                }
            });
    }

    private void loadRewarded() {
        if (loadingRewarded || rewardedAd != null) return;
        loadingRewarded = true;
        rewState = "LOADING";
        RewardedAd.load(this, BuildConfig.REWARDED_AD_UNIT_ID, new AdRequest.Builder().build(),
            new RewardedAdLoadCallback() {
                @Override
                public void onAdLoaded(RewardedAd ad) {
                    loadingRewarded = false;
                    rewardedAd = ad;
                    rewState = "READY";
                }
                @Override
                public void onAdFailedToLoad(LoadAdError err) {
                    loadingRewarded = false;
                    rewardedAd = null;
                    rewState = "ERR " + err.getCode() + ": " + shortMsg(err.getMessage());
                    handler.postDelayed(MainActivity.this::loadRewarded, 12000);
                }
            });
    }

    private void notifyJs(String kind, boolean rewarded) {
        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript(
                    "window.__onAdFinished && window.__onAdFinished('" + kind + "', " + rewarded + ");", null);
            }
        });
    }

    public class AdBridge {
        @JavascriptInterface
        public String getAdStatus() {
            String mode = BuildConfig.BANNER_AD_UNIT_ID.contains("3940256099942544") ? "TEST" : "LIVE";
            return "v4.5 " + mode + " | SDK:" + sdkState + " | Banner:" + (bannerHiddenByUser ? "HIDDEN" : bannerState) + " | Int:" + intState + " | Video:" + rewState;
        }

        @JavascriptInterface
        public boolean isBannerVisible() {
            return !bannerHiddenByUser;
        }

        @JavascriptInterface
        public void setBannerVisible(boolean visible) {
            setBannerVisibleInternal(visible, true);
        }

        @JavascriptInterface
        public void showInterstitial() {
            runOnUiThread(() -> {
                if (interstitialAd == null) {
                    toast("Interstitial " + intState);
                    loadInterstitial();
                    notifyJs("interstitial", true);
                    return;
                }
                try {
                    InterstitialAd ad = interstitialAd;
                    interstitialAd = null;
                    intState = "SHOWING";
                    ad.setFullScreenContentCallback(new FullScreenContentCallback() {
                        @Override public void onAdDismissedFullScreenContent() { loadInterstitial(); notifyJs("interstitial", true); }
                        @Override public void onAdFailedToShowFullScreenContent(AdError e) {
                            intState = "SHOW_ERR " + e.getCode();
                            toast("Int " + intState);
                            loadInterstitial();
                            notifyJs("interstitial", true);
                        }
                    });
                    ad.show(MainActivity.this);
                } catch (Throwable t) {
                    toast("Int exception: " + shortMsg(t.getMessage()));
                    loadInterstitial();
                    notifyJs("interstitial", true);
                }
            });
        }

        @JavascriptInterface
        public void showRewarded() {
            runOnUiThread(() -> {
                if (rewardedAd == null) {
                    toast("Video not ready (" + rewState + ")");
                    loadRewarded();
                    notifyJs("rewarded", false);
                    return;
                }
                try {
                    RewardedAd ad = rewardedAd;
                    rewardedAd = null;
                    rewState = "SHOWING";
                    final boolean[] earned = {false};
                    ad.setFullScreenContentCallback(new FullScreenContentCallback() {
                        @Override public void onAdShowedFullScreenContent() { rewState = "PLAYING"; }
                        @Override public void onAdDismissedFullScreenContent() { loadRewarded(); notifyJs("rewarded", earned[0]); }
                        @Override public void onAdFailedToShowFullScreenContent(AdError e) {
                            rewState = "SHOW_ERR " + e.getCode();
                            toast("Video " + rewState);
                            loadRewarded();
                            notifyJs("rewarded", false);
                        }
                    });
                    ad.show(MainActivity.this, reward -> earned[0] = true);
                } catch (Throwable t) {
                    toast("Video exception: " + shortMsg(t.getMessage()));
                    loadRewarded();
                    notifyJs("rewarded", false);
                }
            });
        }
    }

    private void enableImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController ctrl = getWindow().getInsetsController();
            if (ctrl != null) {
                ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            );
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) { super.onWindowFocusChanged(hasFocus); if (hasFocus) enableImmersiveMode(); }
    @Override public void onBackPressed() {
        if (webView == null) { super.onBackPressed(); return; }
        webView.evaluateJavascript("(function(){return window.__astraBack ? window.__astraBack() : false;})()",
            value -> { if (!"true".equals(value)) runOnUiThread(() -> MainActivity.super.onBackPressed()); });
    }
    @Override protected void onPause() { super.onPause(); if (bannerView != null) bannerView.pause(); if (webView != null) webView.onPause(); }
    @Override protected void onResume() { super.onResume(); if (bannerView != null && !bannerHiddenByUser) bannerView.resume(); if (webView != null) webView.onResume(); enableImmersiveMode(); }
    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (bannerView != null) { bannerView.destroy(); bannerView = null; }
        if (webView != null) { webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
