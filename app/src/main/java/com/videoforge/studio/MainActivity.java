package com.videoforge.studio;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.graphics.Color;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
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
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import androidx.media3.transformer.Effects;
import androidx.media3.common.MediaItem;
import androidx.media3.common.C;
import androidx.media3.common.audio.SpeedProvider;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.StaticOverlaySettings;
import androidx.media3.effect.TextOverlay;
import androidx.media3.effect.TextureOverlay;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;

@UnstableApi
public final class MainActivity extends Activity {
    private static final String TAG = "VideoForge";
    private static final int PICK_VIDEO = 4102;
    private static final int CREATE_EXPORT = 4103;

    // Official Google rewarded test unit. Replace before production.
    private static final String TEST_REWARDED_UNIT = "ca-app-pub-3940256099942544/5224354917";
    // Official Google banner test unit. Replace before production.
    private static final String TEST_BANNER_UNIT = "ca-app-pub-3940256099942544/9214589741";

    private WebView webView;
    private FrameLayout bannerContainer;
    private AdView bannerAdView;
    private SharedPreferences projectPreferences;
    private ValueCallback<Uri[]> pendingFileCallback;
    private ConsentInformation consentInformation;
    private RewardedAd rewardedAd;
    private boolean rewardedAdLoading = false;
    private boolean adsSdkInitialized = false;
    private Uri selectedVideoUri;
    private Uri pendingExportUri;
    private File pendingExportFile;
    private JSONArray pendingSegments;
    private boolean pendingWatermark;
    private float pendingSpeed = 1.0f;
    private String pendingOverlayText = "";
    private boolean exportPending = false;
    private Transformer activeTransformer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        projectPreferences = getSharedPreferences("videoforge_projects", MODE_PRIVATE);
        String savedVideoUri = projectPreferences.getString("video_uri", null);
        if (savedVideoUri != null) {
            try { selectedVideoUri = Uri.parse(savedVideoUri); }
            catch (Exception ignored) { selectedVideoUri = null; }
        }
        webView = new WebView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        root.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        bannerContainer = new FrameLayout(this);
        bannerContainer.setVisibility(View.GONE);
        root.addView(bannerContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSupportZoom(false);

        webView.addJavascriptInterface(new AdsBridge(), "VideoForgeAds");
        webView.addJavascriptInterface(new ExportBridge(), "VideoForgeNative");
        webView.addJavascriptInterface(new ProjectBridge(), "VideoForgeProjects");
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
            loadRewardedAd();
            loadBannerAd();
        }));
    }


    private void loadBannerAd() {
        if (!adsSdkInitialized || isFinishing() || bannerAdView != null || bannerContainer == null) return;
        float density = getResources().getDisplayMetrics().density;
        int widthDp = Math.max(1, (int) (getResources().getDisplayMetrics().widthPixels / density));
        bannerAdView = new AdView(this);
        bannerAdView.setAdUnitId(TEST_BANNER_UNIT);
        bannerAdView.setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(this, widthDp));
        bannerAdView.setAdListener(new AdListener() {
            @Override public void onAdLoaded() {
                if (bannerContainer != null) bannerContainer.setVisibility(View.VISIBLE);
            }
            @Override public void onAdFailedToLoad(LoadAdError error) {
                Log.d(TAG, "Banner ad not available: " + error.getMessage());
                if (bannerContainer != null) bannerContainer.setVisibility(View.GONE);
            }
        });
        bannerContainer.removeAllViews();
        bannerContainer.addView(bannerAdView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        bannerAdView.loadAd(new AdRequest.Builder().build());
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

    private void startExport(String segmentsJson, boolean watermark, float speed, String overlayText) {
        if (selectedVideoUri == null) {
            sendExportResultToWeb(false, "Importa um vídeo antes de exportar.");
            return;
        }
        if (exportPending || activeTransformer != null) {
            sendExportResultToWeb(false, "Já existe uma exportação em curso.");
            return;
        }
        try {
            pendingSegments = new JSONArray(segmentsJson);
            if (pendingSegments.length() == 0 || pendingSegments.length() > 100) {
                throw new IllegalArgumentException("Invalid segment count");
            }
            for (int i = 0; i < pendingSegments.length(); i++) {
                JSONObject segment = pendingSegments.getJSONObject(i);
                double start = segment.getDouble("start");
                double end = segment.getDouble("end");
                if (!Double.isFinite(start) || !Double.isFinite(end) || start < 0 || end <= start) {
                    throw new IllegalArgumentException("Invalid segment bounds");
                }
            }
        } catch (Exception invalid) {
            sendExportResultToWeb(false, "Os segmentos da timeline são inválidos.");
            return;
        }
        if (!Float.isFinite(speed) || speed < 0.5f || speed > 2.0f) {
            sendExportResultToWeb(false, "A velocidade selecionada não é suportada.");
            return;
        }
        exportPending = true;
        pendingWatermark = watermark;
        pendingSpeed = speed;
        pendingOverlayText = overlayText == null ? "" : overlayText.trim();
        if (pendingOverlayText.length() > 120) pendingOverlayText = pendingOverlayText.substring(0, 120);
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
            List<EditedMediaItem> editedItems = new ArrayList<>();
            for (int i = 0; i < pendingSegments.length(); i++) {
                JSONObject segment = pendingSegments.getJSONObject(i);
                double start = segment.getDouble("start");
                double end = segment.getDouble("end");
                MediaItem.ClippingConfiguration clipping = new MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs((long) (start * 1000d))
                        .setEndPositionMs((long) (end * 1000d))
                        .build();
                MediaItem input = new MediaItem.Builder()
                        .setUri(selectedVideoUri)
                        .setClippingConfiguration(clipping)
                        .build();
                SpeedProvider speedProvider = new SpeedProvider() {
                    @Override public float getSpeed(long timeUs) { return pendingSpeed; }
                    @Override public long getNextSpeedChangeTimeUs(long timeUs) { return C.TIME_UNSET; }
                };
                EditedMediaItem.Builder editedBuilder = new EditedMediaItem.Builder(input)
                        .setSpeed(speedProvider);
                List<TextureOverlay> textOverlays = new ArrayList<>();
                if (pendingWatermark) {
                    StaticOverlaySettings watermarkSettings = new StaticOverlaySettings.Builder()
                            .setOverlayFrameAnchor(-1f, -1f)
                            .setBackgroundFrameAnchor(-0.94f, -0.94f)
                            .setAlphaScale(0.88f)
                            .build();
                    SpannableString watermarkLabel = new SpannableString("VideoForge Studio Ultimate");
                    watermarkLabel.setSpan(new ForegroundColorSpan(Color.WHITE), 0, watermarkLabel.length(),
                            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    textOverlays.add(TextOverlay.createStaticTextOverlay(watermarkLabel, watermarkSettings));
                }
                if (!pendingOverlayText.isEmpty()) {
                    StaticOverlaySettings userTextSettings = new StaticOverlaySettings.Builder()
                            .setOverlayFrameAnchor(0f, -0.72f)
                            .setBackgroundFrameAnchor(0f, -0.72f)
                            .setAlphaScale(1f)
                            .build();
                    SpannableString userLabel = new SpannableString(pendingOverlayText);
                    userLabel.setSpan(new ForegroundColorSpan(Color.WHITE), 0, userLabel.length(),
                            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    textOverlays.add(TextOverlay.createStaticTextOverlay(userLabel, userTextSettings));
                }
                if (!textOverlays.isEmpty()) {
                    OverlayEffect overlayEffect = new OverlayEffect(textOverlays);
                    editedBuilder.setEffects(new Effects(Collections.emptyList(),
                            Collections.singletonList(overlayEffect)));
                }
                editedItems.add(editedBuilder.build());
            }
            EditedMediaItemSequence sequence = EditedMediaItemSequence.withAudioAndVideoFrom(editedItems);
            Composition composition = new Composition.Builder(sequence).build();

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
            activeTransformer.start(composition, pendingExportFile.getAbsolutePath());
        } catch (Exception error) {
            Log.e(TAG, "Could not start local export", error);
            cleanupExport();
            sendExportResultToWeb(false, "Falha ao preparar a exportação.");
        }
    }

    private void finishExportCopy() {
        final File source = pendingExportFile;
        final Uri destination = pendingExportUri;
        new Thread(() -> {
            boolean copied = false;
            try {
                if (source == null || !source.exists() || source.length() == 0) {
                    throw new IOException("Export output is empty");
                }
                try (InputStream in = new FileInputStream(source);
                     OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                    if (out == null) throw new IOException("Cannot open destination");
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.flush();
                }
                copied = true;
            } catch (Exception error) {
                Log.e(TAG, "Could not save exported video", error);
            }
            final boolean saved = copied;
            runOnUiThread(() -> {
                cleanupExport();
                sendExportResultToWeb(saved, saved ? "Vídeo exportado e guardado."
                        : "A exportação terminou, mas não foi possível guardar o ficheiro.");
            });
        }, "VideoForge-Save-Export").start();
    }

    private void cleanupExport() {
        if (pendingExportFile != null) pendingExportFile.delete();
        pendingExportFile = null;
        pendingExportUri = null;
        pendingSegments = null;
        activeTransformer = null;
        exportPending = false;
    }

    private void sendRewardResultToWeb(boolean earned) {
        if (webView == null || isFinishing()) return;
        String script = "if (window.VideoForgeAdsResult) window.VideoForgeAdsResult("
                + (earned ? "true" : "false") + ");";
        webView.evaluateJavascript(script, null);
    }

    private final class ExportBridge {
        @JavascriptInterface
        public void exportVideo(String segmentsJson, boolean watermark, float speed, String overlayText) {
            runOnUiThread(() -> startExport(segmentsJson, watermark, speed, overlayText));
        }
    }

    private File getProjectsDirectory() {
        File directory = new File(getFilesDir(), "projects");
        if (!directory.exists()) directory.mkdirs();
        return directory;
    }

    private File getProjectFile(String id) {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) return null;
        return new File(getProjectsDirectory(), id + ".json");
    }

    private final class ProjectBridge {
        @JavascriptInterface
        public boolean saveProject(String projectJson) {
            File target = null;
            File temporary = null;
            try {
                JSONObject project = new JSONObject(projectJson);
                String id = project.optString("id", "");
                target = getProjectFile(id);
                if (target == null) return false;
                String uri = project.optString("videoUri", "");
                if (selectedVideoUri != null) uri = selectedVideoUri.toString();
                if (uri.isEmpty()) return false;
                project.put("videoUri", uri);
                project.put("updatedAt", System.currentTimeMillis());
                temporary = new File(target.getParentFile(), target.getName() + ".tmp");
                try (OutputStream out = new java.io.FileOutputStream(temporary)) {
                    out.write(project.toString().getBytes("UTF-8"));
                    out.flush();
                }
                if (target.exists() && !target.delete()) throw new IOException("Cannot replace project");
                if (!temporary.renameTo(target)) throw new IOException("Cannot commit project file");
                return true;
            } catch (Exception error) {
                if (temporary != null) temporary.delete();
                Log.e(TAG, "Could not save project", error);
                return false;
            }
        }

        @JavascriptInterface
        public String listProjects() {
            JSONArray result = new JSONArray();
            File[] files = getProjectsDirectory().listFiles((dir, name) -> name.endsWith(".json"));
            if (files == null) return result.toString();
            java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (File file : files) {
                try {
                    JSONObject project = new JSONObject(readProjectFile(file));
                    JSONObject summary = new JSONObject();
                    summary.put("id", project.optString("id", file.getName().replace(".json", "")));
                    summary.put("projectName", project.optString("projectName", "Projeto sem título"));
                    summary.put("fileName", project.optString("fileName", "Vídeo"));
                    summary.put("updatedAt", project.optLong("updatedAt", file.lastModified()));
                    result.put(summary);
                } catch (Exception error) { Log.w(TAG, "Skipping invalid project file " + file.getName()); }
            }
            return result.toString();
        }

        @JavascriptInterface
        public String loadProject(String id) {
            try {
                File file = getProjectFile(id);
                if (file == null || !file.isFile()) return "";
                String json = readProjectFile(file);
                JSONObject project = new JSONObject(json);
                String uri = project.optString("videoUri", "");
                if (!uri.isEmpty()) selectedVideoUri = Uri.parse(uri);
                return json;
            } catch (Exception error) {
                Log.e(TAG, "Could not load project", error);
                return "";
            }
        }

        @JavascriptInterface
        public boolean renameProject(String id, String newName) {
            try {
                String name = newName == null ? "" : newName.trim();
                if (name.isEmpty() || name.length() > 80) return false;
                File file = getProjectFile(id);
                if (file == null || !file.isFile()) return false;
                JSONObject project = new JSONObject(readProjectFile(file));
                project.put("projectName", name);
                project.put("updatedAt", System.currentTimeMillis());
                try (OutputStream out = new java.io.FileOutputStream(file)) {
                    out.write(project.toString().getBytes("UTF-8"));
                    out.flush();
                }
                return true;
            } catch (Exception error) {
                Log.e(TAG, "Could not rename project", error);
                return false;
            }
        }

        @JavascriptInterface
        public boolean deleteProject(String id) {
            File file = getProjectFile(id);
            return file != null && (!file.exists() || file.delete());
        }

        @JavascriptInterface
        public void clearCurrentVideo() { selectedVideoUri = null; }

        private String readProjectFile(File file) throws IOException {
            try (InputStream in = new FileInputStream(file);
                 java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                return out.toString("UTF-8");
            }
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
                final boolean[] earned = {false};
                readyAd.setFullScreenContentCallback(new FullScreenContentCallback() {
                    @Override public void onAdDismissedFullScreenContent() {
                        sendRewardResultToWeb(earned[0]);
                        loadRewardedAd();
                    }
                    @Override public void onAdFailedToShowFullScreenContent(com.google.android.gms.ads.AdError error) {
                        sendRewardResultToWeb(false);
                        loadRewardedAd();
                    }
                });
                readyAd.show(MainActivity.this, rewardItem -> earned[0] = true);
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
                cleanupExport();
                sendExportResultToWeb(false, "Exportação cancelada.");
            }
            return;
        }
        if (requestCode == PICK_VIDEO && pendingFileCallback != null) {
            Uri[] result = resultCode == RESULT_OK && data != null && data.getData() != null
                    ? new Uri[]{data.getData()} : null;
            pendingFileCallback.onReceiveValue(result);
            pendingFileCallback = null;
            if (result != null) {
                selectedVideoUri = result[0];
                try {
                    getContentResolver().takePersistableUriPermission(
                            selectedVideoUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException ignored) { }
            }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (bannerAdView != null) bannerAdView.resume();
    }

    @Override protected void onPause() {
        if (bannerAdView != null) bannerAdView.pause();
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (pendingFileCallback != null) pendingFileCallback.onReceiveValue(null);
        if (activeTransformer != null) activeTransformer.cancel();
        cleanupExport();
        if (bannerAdView != null) { bannerAdView.destroy(); bannerAdView = null; }
        if (webView != null) { webView.removeJavascriptInterface("VideoForgeAds"); webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
