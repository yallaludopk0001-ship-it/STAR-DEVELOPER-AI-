package com.stardeveloperai.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast

/**
 * Puter-powered SubQ Savant chat.
 * Authentication and AI usage remain inside Puter.js; no account token is exposed to Android.
 */
class PuterSavantActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var chatWebView: WebView
    private var popupWebView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 9, 22)
        window.navigationBarColor = Color.rgb(7, 9, 22)
        root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(7, 9, 22)) }
        chatWebView = createWebView(false)
        root.addView(chatWebView, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(chatWebView, true)
        chatWebView.loadDataWithBaseURL(
            "https://yallaludopk0001-ship-it.github.io/",
            pageHtml,
            "text/html",
            "UTF-8",
            null
        )
    }

    private fun createWebView(isPopup: Boolean): WebView = WebView(this).apply {
        setBackgroundColor(Color.rgb(7, 9, 22))
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setSupportMultipleWindows(true)
        settings.loadsImagesAutomatically = true
        webViewClient = WebViewClient()
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                if (!isUserGesture || popupWebView != null) return false
                val popup = createWebView(true)
                popupWebView = popup
                root.addView(popup, FrameLayout.LayoutParams(-1, -1))
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                if (window === popupWebView) {
                    root.removeView(window)
                    window?.destroy()
                    popupWebView = null
                }
            }
        }
    }

    override fun onBackPressed() {
        val popup = popupWebView
        if (popup != null) {
            root.removeView(popup)
            popup.destroy()
            popupWebView = null
        } else if (chatWebView.canGoBack()) {
            chatWebView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        popupWebView?.destroy()
        chatWebView.destroy()
        super.onDestroy()
    }

    private val pageHtml = """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
<title>SubQ Savant · STAR DEVELOPER AI</title>
<style>
*{box-sizing:border-box}body{margin:0;background:#070916;color:#edf0ff;font:15px system-ui,sans-serif}
header{padding:18px 16px;background:#13182d;border-bottom:1px solid #303653}
h1{font-size:17px;margin:0 0 4px}small{color:#a5afcf}
#auth{padding:12px 16px;background:#171d36;display:flex;gap:10px;align-items:center;justify-content:space-between}
button{border:0;border-radius:12px;background:#713bdf;color:white;padding:12px 15px;font-weight:600}
#status{font-size:12px;color:#9da9c8}
#messages{padding:14px;overflow:auto;height:calc(100dvh - 190px)}
.msg{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.5;padding:12px 14px;border-radius:15px;margin:8px 0;max-width:94%}
.user{background:#304f9a;margin-left:auto}.ai{background:#171e38;margin-right:auto}
footer{position:fixed;bottom:0;left:0;right:0;padding:10px;background:#10152a;display:flex;gap:8px}
textarea{flex:1;resize:none;min-height:46px;max-height:120px;border:1px solid #394365;border-radius:12px;background:#090e20;color:white;padding:12px;font:inherit}
#send{min-width:54px}button:disabled{opacity:.5}
</style></head>
<body>
<header><h1>SubQ Savant 1.5</h1><small>Powered by Puter · STAR DEVELOPER AI</small></header>
<div id="auth"><div><b id="account">Sign in to Puter</b><div id="status">Your Puter free allowance applies. No API key needed.</div></div><button id="login">Sign in</button></div>
<div id="messages"><div class="msg ai">Hello! Sign in with your Puter account, then ask SubQ Savant to help with coding and reasoning.</div></div>
<footer><textarea id="prompt" placeholder="Ask SubQ Savant..." rows="1"></textarea><button id="send">Send</button></footer>
<script src="https://js.puter.com/v2/"></script>
<script>
const MODEL="subquadratic/subq-savant-1.5";
const messages=document.getElementById("messages"), status=document.getElementById("status");
const login=document.getElementById("login"), account=document.getElementById("account");
function add(text,cls){const el=document.createElement("div");el.className="msg "+cls;el.textContent=text;messages.appendChild(el);messages.scrollTop=messages.scrollHeight;return el;}
async function refreshAuth(){try{if(puter.auth.isSignedIn()){const u=await puter.auth.getUser();account.textContent="Signed in"+(u.username?" as "+u.username:"");login.textContent="Account";status.textContent="Requests use your Puter account allowance.";}else{account.textContent="Sign in to Puter";login.textContent="Sign in";}}catch(e){status.textContent="Puter connection is not ready. Check internet and retry.";}}
login.addEventListener("click",async()=>{try{if(puter.auth.isSignedIn()){const u=await puter.auth.getUser();add("Signed in as "+(u.username||"Puter user"),"ai");return;}status.textContent="Opening secure Puter sign-in...";await puter.auth.signIn();await refreshAuth();}catch(e){status.textContent="Sign-in failed: "+(e.message||e);}});
async function send(){const box=document.getElementById("prompt"),text=box.value.trim();if(!text)return;box.value="";add(text,"user");const reply=add("Thinking...","ai");document.getElementById("send").disabled=true;try{if(!puter.auth.isSignedIn()){await puter.auth.signIn();}await refreshAuth();const result=await puter.ai.chat(text,{model:MODEL});let content=result?.message?.content??result?.text??result;if(Array.isArray(content))content=content.map(x=>x.text||"").join("");reply.textContent=String(content);if(!String(content).trim())reply.textContent="Puter returned an empty response.";}catch(e){reply.textContent="Request failed: "+(e.message||String(e))+"
Check your Puter account allowance and internet connection.";}finally{document.getElementById("send").disabled=false;messages.scrollTop=messages.scrollHeight;}}
document.getElementById("send").addEventListener("click",send);
document.getElementById("prompt").addEventListener("keydown",e=>{if(e.key==="Enter"&&!e.shiftKey){e.preventDefault();send();}});
refreshAuth();
</script></body></html>
    """.trimIndent()
}
