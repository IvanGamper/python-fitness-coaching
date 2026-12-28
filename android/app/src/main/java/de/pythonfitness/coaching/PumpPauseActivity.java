package de.pythonfitness.coaching;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.webkit.WebViewAssetLoader;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PumpPauseActivity extends ComponentActivity {
    private static final String ASSET_PATH = "/assets/pump-pause/";
    private static final String GAME_URL =
            "https://" + WebViewAssetLoader.DEFAULT_DOMAIN + ASSET_PATH + "index.html";
    private static final int MAX_SAVE_BYTES = 300_000;

    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String[]> openBackup =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::readBackup);
    private final ActivityResultLauncher<String> createBackup =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"),
                    this::writeBackup);

    private WebView game;
    private View saveMenu;
    private View retry;
    private String pendingExport;
    private String pendingImport;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pump_pause);

        View root = findViewById(R.id.pump_pause_screen);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, windowInsets) -> {
                Insets insets = windowInsets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
                return WindowInsets.CONSUMED;
            });
            root.requestApplyInsets();
        }

        if (savedInstanceState != null) {
            pendingExport = savedInstanceState.getString("pendingExport");
            pendingImport = savedInstanceState.getString("pendingImport");
        }
        game = findViewById(R.id.pump_pause_web);
        saveMenu = findViewById(R.id.pump_pause_saves);
        retry = findViewById(R.id.pump_pause_retry);
        findViewById(R.id.pump_pause_back).setOnClickListener(view -> finish());
        saveMenu.setOnClickListener(view -> showSaveMenu());
        retry.setOnClickListener(view -> loadGame());

        WebSettings settings = game.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();
        game.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !GAME_URL.equals(request.getUrl().toString());
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (isGameAsset(url)) {
                    WebResourceResponse response = loader.shouldInterceptRequest(url);
                    if (response != null) {
                        return response;
                    }
                }
                // Ein fehlendes Asset darf keinen Netzwerkabruf auslösen.
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                        Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (GAME_URL.equals(url)) {
                    view.evaluateJavascript("typeof window.pumpPauseFiles === 'object'", ready -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        boolean loaded = "true".equals(ready);
                        saveMenu.setEnabled(loaded);
                        retry.setVisibility(loaded ? View.GONE : View.VISIBLE);
                        if (loaded) {
                            importWhenReady();
                        }
                    });
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    retry.setVisibility(View.VISIBLE);
                }
            }
        });
        loadGame();
    }

    private static boolean isGameAsset(Uri url) {
        String path = url.getPath();
        return "https".equals(url.getScheme())
                && WebViewAssetLoader.DEFAULT_DOMAIN.equals(url.getHost())
                && url.getUserInfo() == null && url.getPort() == -1
                && path != null && path.startsWith(ASSET_PATH);
    }

    private void loadGame() {
        saveMenu.setEnabled(false);
        retry.setVisibility(View.GONE);
        game.loadUrl(GAME_URL);
    }

    private void showSaveMenu() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.pump_pause_saves)
                .setItems(new CharSequence[]{getText(R.string.pump_pause_import),
                        getText(R.string.pump_pause_export)}, (dialog, choice) -> {
                    if (choice == 0) {
                        chooseBackup();
                    } else {
                        exportBackup();
                    }
                })
                .show();
    }

    private void chooseBackup() {
        try {
            openBackup.launch(new String[]{"application/json", "text/plain", "application/octet-stream"});
        } catch (ActivityNotFoundException error) {
            notifyResult(R.string.pump_pause_file_picker_unavailable);
        }
    }

    private void readBackup(Uri uri) {
        if (uri == null) {
            return;
        }
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            notifyResult(R.string.pump_pause_import_failed);
            return;
        }
        files.execute(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) {
                    throw new IOException("Backup could not be opened");
                }
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (data.size() + count > MAX_SAVE_BYTES) {
                        throw new IOException("Backup exceeds size limit");
                    }
                    data.write(buffer, 0, count);
                }
                String json = StandardCharsets.UTF_8.newDecoder()
                        .decode(ByteBuffer.wrap(data.toByteArray())).toString();
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        pendingImport = json;
                        importWhenReady();
                    }
                });
            } catch (IOException | SecurityException error) {
                notifyResult(R.string.pump_pause_import_failed);
            }
        });
    }

    private void importWhenReady() {
        if (pendingImport == null || !saveMenu.isEnabled()) {
            return;
        }
        String json = JSONObject.quote(pendingImport);
        pendingImport = null;
        game.evaluateJavascript("window.pumpPauseFiles.importBackup(" + json + ")", result -> {
            if ("\"busy\"".equals(result)) {
                notifyResult(R.string.pump_pause_wait);
            } else if (!"\"confirm\"".equals(result)) {
                notifyResult(R.string.pump_pause_import_failed);
            }
        });
    }

    private void exportBackup() {
        game.evaluateJavascript("window.pumpPauseFiles.exportBackup()", result -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (result == null || "null".equals(result)) {
                notifyResult(R.string.pump_pause_wait);
                return;
            }
            try {
                Object json = new JSONTokener(result).nextValue();
                if (!(json instanceof String backup)) {
                    notifyResult(R.string.pump_pause_export_failed);
                    return;
                }
                pendingExport = backup;
                createBackup.launch("Pump-Pause.json");
            } catch (JSONException error) {
                notifyResult(R.string.pump_pause_export_failed);
            } catch (ActivityNotFoundException error) {
                pendingExport = null;
                notifyResult(R.string.pump_pause_file_picker_unavailable);
            }
        });
    }

    private void writeBackup(Uri uri) {
        String backup = pendingExport;
        pendingExport = null;
        if (uri == null || backup == null) {
            return;
        }
        files.execute(() -> {
            try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                if (output == null) {
                    throw new IOException("Backup could not be created");
                }
                output.write(backup.getBytes(StandardCharsets.UTF_8));
            } catch (IOException | SecurityException error) {
                notifyResult(R.string.pump_pause_export_failed);
                return;
            }
            notifyResult(R.string.pump_pause_export_done);
        });
    }

    private void notifyResult(int message) {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) {
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putString("pendingExport", pendingExport);
        outState.putString("pendingImport", pendingImport);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        files.shutdown();
        ((ViewGroup) game.getParent()).removeView(game);
        game.destroy();
        super.onDestroy();
    }
}
