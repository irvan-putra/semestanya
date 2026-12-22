package com.vanipy.irvan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** The screen: the map it shows, and what a link in a card does. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {

  private static MainActivity activity() {
    return Robolectric.buildActivity(MainActivity.class).setup().get();
  }

  /** The map view itself: setContentView puts it inside the content frame, not at its id. */
  private static android.webkit.WebView web(MainActivity a) {
    android.view.ViewGroup content =
        (android.view.ViewGroup) a.findViewById(android.R.id.content);
    return (android.webkit.WebView) content.getChildAt(0);
  }

  @Test
  public void theMapIsShownFitToScreenWithPinchZoom() {
    MainActivity a = activity();
    WebSettings s = web(a).getSettings();

    assertTrue("the map is script-driven", s.getJavaScriptEnabled());
    assertTrue("and zooms", s.supportZoom());
    assertTrue("with pinch, not buttons", s.getBuiltInZoomControls());
    assertFalse("no on-screen zoom buttons", s.getDisplayZoomControls());
    assertTrue("starting fit to the screen", s.getLoadWithOverviewMode());
  }

  @Test
  public void theBundledMapIsWhatLoads() {
    MainActivity a = activity();
    android.webkit.WebView web = web(a);

    assertEquals("file:///android_asset/map.html", Shadows.shadowOf(web).getLastLoadedUrl());
  }

  @Test
  public void aLinkInACardOpensInTheBrowserNotInTheMap() {
    MainActivity a = activity();
    android.webkit.WebView web = web(a);

    boolean handled =
        Shadows.shadowOf(web)
            .getWebViewClient()
            .shouldOverrideUrlLoading(web, request("https://example.org/place"));

    assertTrue("the app takes the link away from the map", handled);
    Intent started = Shadows.shadowOf(a).getNextStartedActivity();
    assertNotNull("and hands it to the browser", started);
    assertEquals(Intent.ACTION_VIEW, started.getAction());
    assertEquals("https://example.org/place", started.getDataString());
  }

  @Test
  public void theBundledMapItselfStaysInside() {
    MainActivity a = activity();
    android.webkit.WebView web = web(a);

    boolean handled =
        Shadows.shadowOf(web)
            .getWebViewClient()
            .shouldOverrideUrlLoading(web, request("file:///android_asset/map.html"));

    assertFalse("the map's own page is not sent to a browser", handled);
  }

  @Test
  public void backWalksTheMapBeforeItLeavesTheApp() {
    MainActivity a = activity();
    android.webkit.WebView web = web(a);
    Shadows.shadowOf(web).setCanGoBack(true);

    a.onBackPressed();

    assertTrue("the map goes back a step", Shadows.shadowOf(web).getGoBackInvocations() > 0);
    assertFalse("and the app stays open", a.isFinishing());
  }

  @Test
  public void backAtTheStartOfTheMapLeavesTheApp() {
    MainActivity a = activity();

    a.onBackPressed();

    assertTrue("there is nowhere back to go", a.isFinishing());
  }

  private static WebResourceRequest request(String url) {
    return new WebResourceRequest() {
      @Override
      public Uri getUrl() {
        return Uri.parse(url);
      }

      @Override
      public boolean isForMainFrame() {
        return true;
      }

      @Override
      public boolean isRedirect() {
        return false;
      }

      @Override
      public boolean hasGesture() {
        return false;
      }

      @Override
      public String getMethod() {
        return "GET";
      }

      @Override
      public java.util.Map<String, String> getRequestHeaders() {
        return new java.util.HashMap<>();
      }
    };
  }

    @Test
    public void aPhoneWithNoBrowserLeavesTheMapWhereItIs() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.webkit.WebView web = web(activity);
        MainActivity.Launcher shipped = MainActivity.openExternal;
        MainActivity.openExternal = (from, intent) -> { throw new IllegalStateException("no browser"); };
        try {
            boolean handled = web.getWebViewClient()
                .shouldOverrideUrlLoading(web, request("https://example.org/place"));

            assertTrue("the map still does not navigate away", handled);
            assertNull("and nothing was started", org.robolectric.Shadows.shadowOf(activity).getNextStartedActivity());
        } finally {
            MainActivity.openExternal = shipped;
        }
    }
}
