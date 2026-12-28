package tn.skander.imprimer;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final String SITE = "https://skander2905.github.io/img2pdf/";
    private static final int PICK = 1;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private File pdf;
    private OutputStream pdfOut;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF4F46E5);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(Intent.createChooser(i, "Choisir les photos"), PICK);
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidPrint");
        // a local test server may replace the site; nothing else may get the print bridge
        String url = getIntent().getStringExtra("url");
        web.loadUrl(url != null && url.startsWith("http://localhost:") ? url : SITE);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != PICK || fileCallback == null) return;
        Uri[] uris = null;
        if (result == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                uris = new Uri[clip.getItemCount()];
                for (int i = 0; i < uris.length; i++) uris[i] = clip.getItemAt(i).getUri();
            } else if (data.getData() != null) {
                uris = new Uri[] { data.getData() };
            }
        }
        fileCallback.onReceiveValue(uris);
        fileCallback = null;
    }

    private class Bridge {
        @JavascriptInterface
        public void begin() throws Exception {
            if (pdfOut != null) pdfOut.close();
            pdf = new File(getCacheDir(), "photos.pdf");
            pdfOut = new FileOutputStream(pdf);
        }

        @JavascriptInterface
        public void chunk(String base64) throws Exception {
            pdfOut.write(Base64.decode(base64, Base64.DEFAULT));
        }

        @JavascriptInterface
        public void print(final int pages, final boolean landscape) throws Exception {
            pdfOut.close();
            pdfOut = null;
            runOnUiThread(new Runnable() {
                public void run() { openPrintScreen(pages, landscape); }
            });
        }
    }

    private void openPrintScreen(final int pages, boolean landscape) {
        final File file = pdf;
        PrintAttributes attrs = new PrintAttributes.Builder()
                .setMediaSize(landscape ? PrintAttributes.MediaSize.ISO_A4.asLandscape()
                                        : PrintAttributes.MediaSize.ISO_A4.asPortrait())
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build();
        PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
        pm.print("Photos", new PrintDocumentAdapter() {
            @Override
            public void onLayout(PrintAttributes oldA, PrintAttributes newA, CancellationSignal cancel,
                                 LayoutResultCallback cb, Bundle extras) {
                if (cancel.isCanceled()) { cb.onLayoutCancelled(); return; }
                cb.onLayoutFinished(new PrintDocumentInfo.Builder("photos.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(pages).build(), !newA.equals(oldA));
            }

            @Override
            public void onWrite(PageRange[] ranges, ParcelFileDescriptor dest, CancellationSignal cancel,
                                WriteResultCallback cb) {
                try (InputStream in = new FileInputStream(file);
                     OutputStream out = new FileOutputStream(dest.getFileDescriptor())) {
                    byte[] buf = new byte[65536];
                    for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                    cb.onWriteFinished(new PageRange[] { PageRange.ALL_PAGES });
                } catch (Exception e) {
                    cb.onWriteFailed(e.toString());
                }
            }
        }, attrs);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
