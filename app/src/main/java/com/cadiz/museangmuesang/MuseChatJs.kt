package com.cadiz.museangmuesang

import org.json.JSONObject
import org.json.JSONTokener

/**
 * JavaScript DEFENSIF untuk halaman chat muse.ai (Tahap 2: broadcast &
 * mode operan). Struktur DOM halaman Muse tidak punya API resmi, jadi
 * semua pencarian memakai BANYAK strategi dan semua kegagalan dilaporkan
 * balik sebagai JSON {ok:false, reason:"..."} — tidak pernah gagal diam.
 * Alasan kegagalan ditampilkan ke pengguna sebagai status/toast.
 *
 * Strategi kolom input: textarea, [contenteditable="true"], [role="textbox"],
 * input[type="text"] — yang terlihat saja, diberi skor (placeholder/aria-label
 * berbau chat, posisi di separuh bawah layar, lebar) lalu dipilih terbaik.
 *
 * Mengisi nilai kompatibel React: untuk textarea/input dipakai native value
 * setter dari prototype + event input/change; untuk contenteditable dipakai
 * select-all + execCommand('insertText') (jalan di editor React/Slate),
 * fallback textContent + InputEvent.
 *
 * Tombol kirim: aria-label mengandung "send"/"kirim" → tombol submit di
 * wadah terdekat kolom input → tombol type=submit mana pun yang terlihat.
 *
 * Ekstraksi jawaban terakhir: beberapa selektor kandidat elemen pesan
 * asisten; fallback heuristik blok teks panjang terakhir di dokumen.
 */
object MuseChatJs {

    data class FillResult(val ok: Boolean, val sent: Boolean, val reason: String)
    data class ExtractResult(val ok: Boolean, val text: String, val reason: String)

    /** Skrip mengisi [message] ke kolom chat; bila [autoSend] juga klik kirim. */
    fun fillScript(message: String, autoSend: Boolean): String {
        val msg = JSONObject.quote(message)
        val auto = if (autoSend) "true" else "false"
        return """
        (function(){
          var TEXT = $msg;
          var AUTO = $auto;
          function out(o){ return JSON.stringify(o); }
          function visible(el){
            if(!el) return false;
            var r = el.getClientRects();
            if(!r || r.length === 0) return false;
            var st = window.getComputedStyle(el);
            return st.display !== 'none' && st.visibility !== 'hidden';
          }
          function scoreInput(el){
            var s = 0;
            var hint = '';
            try { hint = ((el.getAttribute('placeholder')||'') + ' ' + (el.getAttribute('aria-label')||'')).toLowerCase(); } catch(e){}
            if(/chat|pesan|message|tanya|ask|tulis|write|prompt|muse/.test(hint)) s += 50;
            var r = el.getBoundingClientRect();
            if(r){
              s += Math.min(40, Math.floor(r.width / 20));
              if(r.top > window.innerHeight * 0.35) s += 20;
            }
            if(el.tagName === 'TEXTAREA') s += 10;
            if(el.isContentEditable) s += 8;
            return s;
          }
          function findInput(){
            var sels = ['textarea','[contenteditable="true"]','[role="textbox"]','input[type="text"]'];
            var cands = [];
            for(var i = 0; i < sels.length; i++){
              var list = document.querySelectorAll(sels[i]);
              for(var j = 0; j < list.length; j++){
                if(visible(list[j])) cands.push(list[j]);
              }
            }
            if(!cands.length) return null;
            cands.sort(function(a,b){ return scoreInput(b) - scoreInput(a); });
            return cands[0];
          }
          function setValue(el){
            try { el.focus(); } catch(e){}
            if(el.isContentEditable){
              try {
                var sel = window.getSelection();
                var range = document.createRange();
                range.selectNodeContents(el);
                sel.removeAllRanges();
                sel.addRange(range);
                if(document.execCommand('insertText', false, TEXT)) return true;
              } catch(e){}
              el.textContent = TEXT;
              try { el.dispatchEvent(new InputEvent('input', {bubbles:true, inputType:'insertText', data:TEXT})); } catch(e){}
              return (el.textContent || '').trim().length > 0;
            }
            var proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
            var desc = Object.getOwnPropertyDescriptor(proto, 'value');
            if(desc && desc.set){ desc.set.call(el, TEXT); } else { el.value = TEXT; }
            el.dispatchEvent(new Event('input', {bubbles:true}));
            el.dispatchEvent(new Event('change', {bubbles:true}));
            return (el.value || '').length > 0;
          }
          function labelOf(b){
            var s = '';
            try { s = ((b.getAttribute('aria-label')||'') + ' ' + (b.getAttribute('title')||'') + ' ' + (b.textContent||'')); } catch(e){}
            return s.toLowerCase();
          }
          function findSendButton(input){
            var all = document.querySelectorAll('button, [role="button"], input[type="submit"]');
            var i, b;
            for(i = 0; i < all.length; i++){
              b = all[i];
              var lab = labelOf(b);
              if((lab.indexOf('send') !== -1 || lab.indexOf('kirim') !== -1) && visible(b) && !b.disabled) return b;
            }
            var node = input;
            for(var depth = 0; depth < 6 && node; depth++){
              node = node.parentElement;
              if(!node || !node.querySelectorAll) continue;
              var subs = node.querySelectorAll('button[type="submit"], input[type="submit"]');
              for(i = 0; i < subs.length; i++){
                if(visible(subs[i]) && !subs[i].disabled) return subs[i];
              }
              var btns = node.querySelectorAll('button:not([disabled])');
              if(btns.length && btns.length <= 4){
                var last = btns[btns.length - 1];
                if(visible(last)) return last;
              }
            }
            return null;
          }
          try {
            var input = findInput();
            if(!input) return out({ok:false, sent:false, reason:'Kolom chat tidak ditemukan — mungkin slot belum login atau tampilan Muse berubah'});
            if(!setValue(input)) return out({ok:false, sent:false, reason:'Kolom chat ditemukan tapi teks gagal dimasukkan'});
            if(!AUTO) return out({ok:true, sent:false, reason:''});
            var btn = findSendButton(input);
            if(!btn) return out({ok:true, sent:false, reason:'Teks terisi, tapi tombol kirim tidak ditemukan'});
            btn.click();
            return out({ok:true, sent:true, reason:''});
          } catch(e){
            return out({ok:false, sent:false, reason:'Error JS: ' + (e && e.message ? e.message : e)});
          }
        })();
        """.trimIndent()
    }

    /** Skrip mengambil teks jawaban Muse terakhir yang terlihat di halaman. */
    fun extractLastAnswerScript(): String = """
        (function(){
          function out(o){ return JSON.stringify(o); }
          function clean(s){ return (s || '').replace(/[ \t]+/g, ' ').replace(/\n{3,}/g, '\n\n').trim(); }
          try {
            var sels = [
              '[data-role="assistant"]', '[data-author="assistant"]',
              '[data-testid*="assistant"]', '.assistant-message',
              '.message-assistant', '[class*="AssistantMessage"]',
              '[class*="assistant"]', 'article'
            ];
            var i, j, list, t;
            for(i = 0; i < sels.length; i++){
              list = document.querySelectorAll(sels[i]);
              for(j = list.length - 1; j >= 0; j--){
                t = clean(list[j].innerText);
                if(t.length >= 20) return out({ok:true, text:t.substring(0, 6000), reason:''});
              }
            }
            // Fallback heuristik: blok teks panjang terakhir yang tampak
            // seperti isi pesan (bukan menu/navigasi).
            var blocks = document.querySelectorAll('main p, main li, main pre, main div, p, li, pre');
            var best = '';
            for(i = 0; i < blocks.length; i++){
              var el = blocks[i];
              if(el.children && el.children.length > 3) continue;
              t = clean(el.innerText);
              if(t.length >= 80 && t.length <= 20000) best = t;
            }
            if(best) return out({ok:true, text:best.substring(0, 6000), reason:''});
            return out({ok:false, text:'', reason:'Tidak ada jawaban yang bisa diambil dari halaman ini (belum ada percakapan atau tampilan Muse berubah)'});
          } catch(e){
            return out({ok:false, text:'', reason:'Error JS: ' + (e && e.message ? e.message : e)});
          }
        })();
        """.trimIndent()

    /** evaluateJavascript mengembalikan string JS sebagai JSON string — buka bungkusnya. */
    private fun unwrap(raw: String?): String? {
        if (raw == null || raw == "null") return null
        return try {
            JSONTokener(raw).nextValue() as? String
        } catch (e: Exception) {
            null
        }
    }

    fun parseFillResult(raw: String?): FillResult {
        val s = unwrap(raw) ?: return FillResult(false, false, "Halaman tidak menjawab (JS tidak jalan)")
        return try {
            val o = JSONObject(s)
            FillResult(o.optBoolean("ok"), o.optBoolean("sent"), o.optString("reason"))
        } catch (e: Exception) {
            FillResult(false, false, "Jawaban halaman tidak terbaca")
        }
    }

    fun parseExtractResult(raw: String?): ExtractResult {
        val s = unwrap(raw) ?: return ExtractResult(false, "", "Halaman tidak menjawab (JS tidak jalan)")
        return try {
            val o = JSONObject(s)
            ExtractResult(o.optBoolean("ok"), o.optString("text"), o.optString("reason"))
        } catch (e: Exception) {
            ExtractResult(false, "", "Jawaban halaman tidak terbaca")
        }
    }
}
