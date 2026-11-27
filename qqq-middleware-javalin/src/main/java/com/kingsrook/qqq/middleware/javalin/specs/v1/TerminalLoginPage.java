/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2026.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kingsrook.qqq.middleware.javalin.specs.v1;


/*******************************************************************************
 ** The built-in terminal login approval page (GET /terminalLogin/authorize),
 ** for servers without the Next UI: self-contained (no external resources),
 ** its script and style allowed only by a per-response CSP nonce, and the code
 ** placed only in an escaped attribute (read back as text).  It calls lookup,
 ** approve (with X-QQQ-Terminal-Approve: 1, using the browser's session) and
 ** deny relative to its own URL.
 *******************************************************************************/
final class TerminalLoginPage
{

   /*******************************************************************************
    ** not instantiable
    *******************************************************************************/
   private TerminalLoginPage()
   {
   }



   /*******************************************************************************
    ** The page for a code (as the user's link carried it) and CSP nonce.
    *******************************************************************************/
   static String render(String code, String nonce)
   {
      return ("""
         <!doctype html>
         <html lang="en">
         <head>
         <meta charset="utf-8">
         <meta name="viewport" content="width=device-width, initial-scale=1">
         <meta name="referrer" content="no-referrer">
         <title>Approve terminal sign-in</title>
         <style nonce="%NONCE%">
         body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#f5f6f8;color:#1d2330;margin:0;padding:16px}
         main{max-width:440px;margin:10vh auto;background:#fff;border-radius:12px;box-shadow:0 2px 12px rgba(0,0,0,.08);padding:28px}
         h1{font-size:1.25rem;margin:0 0 12px}
         .code{font-family:ui-monospace,Menlo,Consolas,monospace;font-size:1.6rem;letter-spacing:.12em;margin:12px 0}
         .muted{color:#5b6475}
         .actions{display:flex;gap:12px;margin-top:20px}
         button{font:inherit;padding:10px 18px;border-radius:8px;border:1px solid #c5cad3;background:#fff;cursor:pointer}
         button.primary{background:#2457d6;border-color:#2457d6;color:#fff}
         [hidden]{display:none!important}
         </style>
         </head>
         <body data-code="%CODE%">
         <main>
         <h1>Approve terminal sign-in</h1>
         <p id="client" class="muted">Checking the code&hellip;</p>
         <div id="code" class="code"></div>
         <p id="message" role="status"></p>
         <p id="signin" hidden><a href="/">Sign in</a>, then come back to this page.</p>
         <div id="actions" class="actions" hidden>
         <button id="approve" class="primary" type="button">Approve</button>
         <button id="deny" type="button">Deny</button>
         </div>
         </main>
         <script nonce="%NONCE%">
         (function(){
           var code = document.body.getAttribute("data-code") || "";
           function el(id){ return document.getElementById(id); }
           function say(text){ el("message").textContent = text; }
           function post(path, body, headers){
             var h = {"Content-Type":"application/json"};
             for(var k in (headers || {})){ h[k] = headers[k]; }
             return fetch(path, {method:"POST", credentials:"same-origin", headers:h, body:JSON.stringify(body)});
           }
           function done(text){ el("actions").hidden = true; say(text); }
           if(!code){ el("client").textContent = ""; say("This link has no code. Start the sign-in again from your terminal."); return; }
           fetch("lookup?userCode=" + encodeURIComponent(code), {credentials:"same-origin"}).then(function(r){
             if(!r.ok){ throw new Error(); }
             return r.json();
           }).then(function(info){
             var who = info.clientName || "A terminal";
             el("client").textContent = who + (info.clientHost ? " on " + info.clientHost : "") + " wants to sign in as you. Make sure this code matches your terminal:";
             el("code").textContent = info.userCode;
             el("actions").hidden = false;
           }).catch(function(){
             el("client").textContent = "";
             say("This code is unknown or has expired. Start the sign-in again from your terminal.");
           });
           el("approve").addEventListener("click", function(){
             post("approve", {userCode:code}, {"X-QQQ-Terminal-Approve":"1"}).then(function(r){
               if(r.status === 401){ el("signin").hidden = false; say("You are not signed in."); return; }
               if(!r.ok){ done("This code could not be approved: it is unknown or has expired."); return; }
               return r.json().then(function(body){
                 var name = body.user && (body.user.displayName || body.user.name || body.user.email);
                 done("Approved" + (name ? " as " + name : "") + ". You can close this page and return to your terminal.");
               });
             }).catch(function(){ say("Something went wrong. Try again."); });
           });
           el("deny").addEventListener("click", function(){
             post("deny", {userCode:code}).then(function(){ done("Denied. The terminal was not signed in."); })
               .catch(function(){ say("Something went wrong. Try again."); });
           });
         })();
         </script>
         </body>
         </html>
         """
         .replace("%NONCE%", nonce)
         .replace("%CODE%", escapeHtml(code)));
   }



   /*******************************************************************************
    ** Escape text for an HTML attribute or element.
    *******************************************************************************/
   static String escapeHtml(String value)
   {
      StringBuilder rs = new StringBuilder(value.length());
      for(char c : value.toCharArray())
      {
         switch(c)
         {
            case '&' -> rs.append("&amp;");
            case '<' -> rs.append("&lt;");
            case '>' -> rs.append("&gt;");
            case '"' -> rs.append("&quot;");
            case '\'' -> rs.append("&#39;");
            default -> rs.append(c);
         }
      }
      return (rs.toString());
   }
}
