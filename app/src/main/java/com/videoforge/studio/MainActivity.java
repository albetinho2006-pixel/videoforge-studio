package com.videoforge.studio;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

public final class MainActivity extends Activity {
    private static final String TAG = "VideoForge";
    private static final int PICK_VIDEO = 4102;

    // Google demo ad unit. Replace with the app's own AdMob unit before release.
    private static final String TEST_INTERSTITIAL_UNIT = "ca-app-pub-3940256099942544/1033173712";
    // Official Google rewarded test unit. Replace before production.
    private static final String TEST_REWARDED_UNIT = "ca-app-pub-3940256099942544/5224354917";

    private WebView webView;
    private ValueCallback<Uri[]> pendingFileCallback;
    private ConsentInformation consentInformation;
    private InterstitialAd interstitialAd;
    private RewardedAd rewardedAd;
    private boolean rewardedAdLoading = false;
    private boolean adsSdkInitialized = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSupportZoom(false);

        webView.addJavascriptInterface(new AdsBridge(), "VideoForgeAds");
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !"file".equals(request.getUrl().getScheme());
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (pendingFileCallback != null) pendingFileCallback.onReceiveValue(null);
                pendingFileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("video/*");
                startActivityForResult(intent, PICK_VIDEO);
                return true;
            }
        });
        webView.loadUrl("file:///android_asset/www/index.html");
        prepareConsentAndAds();
    }

    private void prepareConsentAndAds() {
        consentInformation = UserMessagingPlatform.getConsentInformation(this);
        ConsentRequestParameters params = new ConsentRequestParameters.Builder().build();
        consentInformation.requestConsentInfoUpdate(
                this,
                params,
                () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(
                        this,
                        formError -> {
                            if (consentInformation.canRequestAds()) initializeAdsSdk();
                        }),
                requestError -> {
                    Log.w(TAG, "Consent information update failed: " + requestError.getMessage());
                    if (consentInformation.canRequestAds()) initializeAdsSdk();
                });
        if (consentInformation.canRequestAds()) initializeAdsSdk();
    }

    private void initializeAdsSdk() {
        if (adsSdkInitialized) return;
        adsSdkInitialized = true;
        MobileAds.initialize(this, initializationStatus -> runOnUiThread(() -> {
            loadInterstitial();
            loadRewardedAd();
        }));
    }

    private void loadInterstitial() {
        if (!adsSdkInitialized || isFinishing()) return;
        AdRequest request = new AdRequest.Builder().build();
        InterstitialAd.load(this, TEST_INTERSTITIAL_UNIT, request, new InterstitialAdLoadCallback() {
            @Override public void onAdLoaded(InterstitialAd ad) {
                interstitialAd = ad;
                interstitialAd.setFullScreenContentCallback(new FullScreenContentCallback() {
                    @Override public void onAdDismissedFullScreenContent() {
                        interstitialAd = null;
                        loadInterstitial();
                    }
                    @Override public void onAdFailedToShowFullScreenContent(com.google.android.gms.ads.AdError error) {
                        interstitialAd = null;
                        loadInterstitial();
                    }
                });
            }
            @Override public void onAdFailedToLoad(LoadAdError error) {
                interstitialAd = null;
                Log.d(TAG, "Interstitial not available: " + error.getMessage());
            }
        });
    }

    private void loadRewardedAd() {
        if (!adsSdkInitialized || isFinishing() || rewardedAd != null || rewardedAdLoading) return;
        rewardedAdLoading = true;
        RewardedAd.load(this, TEST_REWARDED_UNIT, new AdRequest.Builder().build(),
                new RewardedAdLoadCallback() {
                    @Override public void onAdLoaded(RewardedAd ad) {
                        rewardedAdLoading = false;
                        rewardedAd = ad;
                    }
                    @Override public void onAdFailedToLoad(LoadAdError error) {
                        rewardedAdLoading = false;
                        rewardedAd = null;
                        Log.d(TAG, "Rewarded ad not available: " + error.getMessage());
                    }
                });
    }

    private void sendRewardResultToWeb(boolean earned) {
        if (webView == null || isFinishing()) return;
        String script = "if (window.VideoForgeAdsResult) window.VideoForgeAdsResult("
                + (earned ? "true" : "false") + ");";
        webView.evaluateJavascript(script, null);
    }

    private final class AdsBridge {
        @JavascriptInterface
        public void requestNoWatermarkReward() {
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (rewardedAd == null) {
                    sendRewardResultToWeb(false);
                    loadRewardedAd();
                    return;
                }
                RewardedAd readyAd = rewardedAd;
                rewardedAd = null;
                readyAd.setFullScreenContentCallback(new FullScreenContentCallback() {
                    @Override public void onAdDismissedFullScreenContent() { loadRewardedAd(); }
                    @Override public void onAdFailedToShowFullScreenContent(com.google.android.gms.ads.AdError error) {
                        sendRewardResultToWeb(false);
                        loadRewardedAd();
                    }
                });
                readyAd.show(MainActivity.this, rewardItem -> sendRewardResultToWeb(true));
            });
        }

        @JavascriptInterface
        public void onExportCompleted() {
            runOnUiThread(() -> {
                // Ads never block export. They are considered only after a successful export.
                if (isFinishing() || interstitialAd == null) {
                    loadInterstitial();
                    return;
                }
                InterstitialAd readyAd = interstitialAd;
                interstitialAd = null;
                readyAd.show(MainActivity.this);
            });
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_VIDEO && pendingFileCallback != null) {
            Uri[] result = resultCode == RESULT_OK && data != null && data.getData() != null
                    ? new Uri[]{data.getData()} : null;
            pendingFileCallback.onReceiveValue(result);
            pendingFileCallback = null;
        }
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (pendingFileCallback != null) pendingFileCallback.onReceiveValue(null);
        if (webView != null) { webView.removeJavascriptInterface("VideoForgeAds"); webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
