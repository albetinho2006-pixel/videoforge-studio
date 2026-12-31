package com.videoforge.studio;

import android.app.Activity;
import android.content.Intent;
import android.content.ContentResolver;
import android.os.Environment;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.graphics.Color;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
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

import androidx.media3.common.Effects;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.StaticOverlaySettings;
import androidx.media3.effect.TextOverlay;
import androidx.media3.effect.TextureOverlay;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;

@UnstableApi
public final class MainActivity extends Activity {
    private static final String TAG = "VideoForge";
    private static final int PICK_VIDEO = 4102;
    private static final int CREATE_EXPORT = 4103;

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
    private Uri selectedVideoUri;
    private Uri pendingExportUri;
    private File pendingExportFile;
    private double pendingTrimStart;
    private double pendingTrimEnd;
    private boolean pendingWatermark;
    private Transformer activeTransformer;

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
        webView.addJavascriptInterface(new ExportBridge(), "VideoForgeNative");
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

    private void sendExportResultToWeb(boolean success, String message) {
        if (webView == null || isFinishing()) return;
        String safe = message.replace("\\", "\\\\").replace("'", "\\'");
        String script = "if (window.VideoForgeExportResult) window.VideoForgeExportResult("
                + (success ? "true" : "false") + ", '" + safe + "');";
        webView.evaluateJavascript(script, null);
    }

    private void startExport(double startSeconds, double endSeconds, boolean watermark) {
        if (selectedVideoUri == null) {
            sendExportResultToWeb(false, "Importa um vídeo antes de exportar.");
            return;
        }
        if (activeTransformer != null) {
            sendExportResultToWeb(false, "Já existe uma exportação em curso.");
            return;
        }
        if (!Double.isFinite(startSeconds) || !Double.isFinite(endSeconds)
                || startSeconds < 0 || endSeconds <= startSeconds) {
            sendExportResultToWeb(false, "Intervalo de exportação inválido.");
            return;
        }
        pendingTrimStart = startSeconds;
        pendingTrimEnd = endSeconds;
        pendingWatermark = watermark;
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.setType("video/mp4");
        create.putExtra(Intent.EXTRA_TITLE, "VideoForge-Export.mp4");
        startActivityForResult(create, CREATE_EXPORT);
    }

    private void runLocalExport() {
        if (pendingExportUri == null || selectedVideoUri == null) return;
        try {
            pendingExportFile = new File(getCacheDir(), "videoforge-" + System.currentTimeMillis() + ".mp4");
            MediaItem.ClippingConfiguration clipping = new MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs((long) (pendingTrimStart * 1000d))
                    .setEndPositionMs((long) (pendingTrimEnd * 1000d))
                    .build();
            MediaItem input = new MediaItem.Builder()
                    .setUri(selectedVideoUri)
                    .setClippingConfiguration(clipping)
                    .build();

            EditedMediaItem.Builder editedBuilder = new EditedMediaItem.Builder(input);
            if (pendingWatermark) {
                StaticOverlaySettings settings = new StaticOverlaySettings.Builder()
                        .setOverlayFrameAnchor(-1f, -1f)
                        .setBackgroundFrameAnchor(-0.94f, -0.94f)
                        .setAlphaScale(0.88f)
                        .build();
                SpannableString label = new SpannableString("VideoForge Studio Ultimate");
                label.setSpan(new ForegroundColorSpan(Color.WHITE), 0, label.length(),
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                TextOverlay overlay = TextOverlay.createStaticTextOverlay(label, settings);
                OverlayEffect overlayEffect = new OverlayEffect(Collections.singletonList(overlay));
                editedBuilder.setEffects(new Effects(Collections.emptyList(),
                        Collections.singletonList(overlayEffect)));
            }

            Transformer.Listener listener = new Transformer.Listener() {
                @Override public void onCompleted(Composition composition, ExportResult result) {
                    finishExportCopy();
                }
                @Override public void onError(Composition composition, ExportResult result,
                                             ExportException exception) {
                    Log.e(TAG, "Video export failed", exception);
                    cleanupExport();
                    sendExportResultToWeb(false, "Não foi possível exportar este vídeo neste dispositivo.");
                }
            };
            activeTransformer = new Transformer.Builder(this).addListener(listener).build();
            activeTransformer.start(editedBuilder.build(), pendingExportFile.getAbsolutePath());
        } catch (Exception error) {
            Log.e(TAG, "Could not start local export", error);
            cleanupExport();
            sendExportResultToWeb(false, "Falha ao preparar a exportação.");
        }
    }

    private void finishExportCopy() {
        boolean copied = false;
        try {
            if (pendingExportFile == null || !pendingExportFile.exists() || pendingExportFile.length() == 0) {
                throw new IOException("Export output is empty");
            }
            try (InputStream in = new FileInputStream(pendingExportFile);
                 OutputStream out = getContentResolver().openOutputStream(pendingExportUri, "w")) {
                if (out == null) throw new IOException("Cannot open destination");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
            }
            copied = true;
        } catch (Exception error) {
            Log.e(TAG, "Could not save exported video", error);
        } finally {
            cleanupExport();
        }
        sendExportResultToWeb(copied, copied ? "Vídeo exportado e guardado." : "A exportação terminou, mas não foi possível guardar o ficheiro.");
        if (copied) {
            AdsBridge bridge = new AdsBridge();
            bridge.onExportCompleted();
        }
    }

    private void cleanupExport() {
        if (pendingExportFile != null) pendingExportFile.delete();
        pendingExportFile = null;
        pendingExportUri = null;
        activeTransformer = null;
    }

    private void sendRewardResultToWeb(boolean earned) {
        if (webView == null || isFinishing()) return;
        String script = "if (window.VideoForgeAdsResult) window.VideoForgeAdsResult("
                + (earned ? "true" : "false") + ");";
        webView.evaluateJavascript(script, null);
    }

    private final class ExportBridge {
        @JavascriptInterface
        public void exportVideo(double startSeconds, double endSeconds, boolean watermark) {
            runOnUiThread(() -> startExport(startSeconds, endSeconds, watermark));
        }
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
        if (requestCode == CREATE_EXPORT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                pendingExportUri = data.getData();
                runLocalExport();
            } else {
                sendExportResultToWeb(false, "Exportação cancelada.");
            }
            return;
        }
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
        if (activeTransformer != null) activeTransformer.cancel();
        cleanupExport();
        if (webView != null) { webView.removeJavascriptInterface("VideoForgeAds"); webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
