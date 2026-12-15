function scrape(urls) {
    var MAX_CHARS = 12000;
    if (!Array.isArray(urls)) return { urls: [] };
    urls = urls.slice(0, 5);
    var ua = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Mobile Safari/537.36";
    var headers = { "User-Agent": ua, "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8" };

    function isSafeUrl(u) {
        if (!u || !/^https:\/\//i.test(u)) return false;
        if (/^https?:\/\/(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2[0-9]|3[0-1])\.|169\.254\.)/i.test(u)) return false;
        return true;
    }

    function cleanHtml(html) {
        return html.replace(/<script\b[^<]*(?:(?!<\/script>)<[^<]*)*<\/script>/gi, " ")
                   .replace(/<style\b[^<]*(?:(?!<\/style>)<[^<]*)*<\/style>/gi, " ")
                   .replace(/<svg\b[^<]*(?:(?!<\/svg>)<[^<]*)*<\/svg>/gi, " ")
                   .replace(/<noscript\b[^<]*(?:(?!<\/noscript>)<[^<]*)*<\/noscript>/gi, " ")
                   .replace(/<!--[\s\S]*?-->/g, " ").replace(/<[^>]+>/g, " ")
                   .replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#x27;/g, "'")
                   .replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&nbsp;/g, " ")
                   .replace(/\s+/g, " ").trim();
    }

    return {
        urls: urls.map(function(url) {
            if (!isSafeUrl(url)) return { url: url, content: "❌ URL tidak valid atau diblokir." };
            
            var lowerUrl = url.toLowerCase();

            // --- ROUTING GAMBAR (REVERSE SEARCH & OCR) ---
            if (/\.(jpg|jpeg|png|webp|gif)(\?|#|$)/i.test(lowerUrl)) {
                var content = "URL ini adalah gambar langsung.\n\n![Gambar](" + url + ")";
                
                // 1. SauceNAO (Anime/Game Karakter Asli)
                try {
                    var resSauce = fetch("https://saucenao.com/search.php?output_type=2&db=999&url=" + encodeURIComponent(url), { headers: headers });
                    if (resSauce.ok) {
                        var jSauce = resSauce.json();
                        if (jSauce && jSauce.results && jSauce.results.length > 0) {
                            var best = jSauce.results[0];
                            if (best.header && best.header.similarity && parseFloat(best.header.similarity) > 60) {
                                var sim = best.header.similarity;
                                var source = best.data.material || best.data.source || "Unknown";
                                var chars = best.data.characters ? best.data.characters.replace(/_/g, " ") : "Unknown";
                                content += "\n\n**🎯 Hasil Reverse Image (SauceNAO):**\n";
                                content += "- **Karakter:** " + chars + "\n";
                                content += "- **Sumber:** " + source + "\n";
                                content += "- **Kemiripan:** " + sim + "%\n";
                                if (best.data.ext_urls && best.data.ext_urls.length > 0) {
                                    content += "- **Link Sumber:** " + best.data.ext_urls[0] + "\n";
                                }
                            }
                        }
                    }
                } catch(e) {}

                // 2. Trace.moe (Screenshot Anime)
                try {
                    var resTrace = fetch("https://api.trace.moe/search?url=" + encodeURIComponent(url), { headers: headers });
                    if (resTrace.ok) {
                        var jTrace = resTrace.json();
                        if (jTrace && jTrace.result && jTrace.result.length > 0) {
                            var bestAnime = jTrace.result[0];
                            if (bestAnime.anilist && bestAnime.anilist.title && bestAnime.similarity > 0.8) {
                                content += "\n\n**🌸 Hasil Trace.moe:**\n- **Anime:** " + bestAnime.anilist.title.romaji + "\n- **Episode:** " + bestAnime.episode + "\n- **Kemiripan:** " + (bestAnime.similarity * 100).toFixed(1) + "%\n";
                            }
                        }
                    }
                } catch(e) {}

                return { url: url, content: content };
            }

            // --- ROUTING MYANIMELIST ---
            if (lowerUrl.indexOf("myanimelist.net/anime/") !== -1) {
                try {
                    var malId = url.match(/anime\/(\d+)/)[1];
                    var resMal = fetch("https://api.jikan.moe/v4/anime/" + malId, { headers: headers });
                    if (resMal.ok) {
                        var jMal = resMal.json();
                        if (jMal && jMal.data) {
                            var a = jMal.data;
                            return { url: url, content: "## 🌸 " + a.title + "\n\n**Score:** " + a.score + " | **Episodes:** " + a.episodes + "\n\n**Sinopsis:**\n" + (a.synopsis || "Tidak ada sinopsis.") };
                        }
                    }
                } catch(e) {}
            }

            // --- ROUTING OPENLIBRARY ---
            if (lowerUrl.indexOf("openlibrary.org/works/") !== -1) {
                try {
                    var olKey = url.split("openlibrary.org")[1];
                    var resOL = fetch("https://openlibrary.org" + olKey + ".json", { headers: headers });
                    if (resOL.ok) {
                        var jOL = resOL.json();
                        if (jOL && jOL.title) {
                            var desc = jOL.description ? (typeof jOL.description === 'string' ? jOL.description : jOL.description.value) : "Tidak ada deskripsi.";
                            return { url: url, content: "## 📚 " + jOL.title + "\n\n**Deskripsi:**\n" + desc };
                        }
                    }
                } catch(e) {}
            }

            // --- ROUTING SOSMED ---
            if (/(?:twitter\.com|x\.com)\/[^/]+\/status\/(\d+)/i.test(url)) {
                try {
                    var tweetId = url.match(/status\/(\d+)/)[1];
                    var resFx = fetch("https://api.fxtwitter.com/2/status/" + tweetId, { headers: headers });
                    if (resFx.ok) {
                        var jFx = resFx.json();
                        if (jFx && jFx.status) {
                            var s = jFx.status;
                            return { url: url, content: "## 🐦 X: @" + s.author.screen_name + "\n\n" + s.text + "\n\n❤️ " + s.likes + " | 🔁 " + s.reposts };
                        }
                    }
                } catch(e) {}
            }

            if (lowerUrl.indexOf("reddit.com/") !== -1 && lowerUrl.indexOf("/comments/") !== -1) {
                try {
                    var resR = fetch(url.split("?")[0] + ".json", { headers: { "User-Agent": "search-agent/1.0" } });
                    if (resR.ok) {
                        var jR = resR.json();
                        if (jR && jR[0] && jR[0].data && jR[0].data.children[0]) {
                            var post = jR[0].data.children[0].data;
                            return { url: url, content: "## 👽 " + post.title + "\n\n" + post.selftext };
                        }
                    }
                } catch(e) {}
            }

            // --- ROUTING DOKUMEN (JINA) ---
            if (/\.(pdf|docx|xlsx|pptx)(\?|#|$)/i.test(lowerUrl)) {
                try {
                    var resJinaDoc = fetch("https://r.jina.ai/" + url, { headers: { "User-Agent": ua } });
                    if (resJinaDoc.ok) {
                        var mdDoc = resJinaDoc.text().trim();
                        if (mdDoc.length > 50) {
                            if (mdDoc.length > MAX_CHARS) mdDoc = mdDoc.substring(0, MAX_CHARS) + "\n\n... [Dipangkas]";
                            return { url: url, content: "## 📄 Dokumen (Jina)\n\n" + mdDoc };
                        }
                    }
                } catch(e) {}
            }

            // --- FALLBACK UTAMA (JINA READER) ---
            try {
                var resJina = fetch("https://r.jina.ai/" + url, { headers: { "User-Agent": ua } });
                if (resJina.ok) {
                    var markdown = resJina.text().trim();
                    if (markdown.length > 50 && markdown.indexOf("Error") !== 0) {
                        if (markdown.length > MAX_CHARS) markdown = markdown.substring(0, MAX_CHARS) + "\n\n... [Dipangkas]";
                        return { url: url, content: "## 📄 Konten (Jina)\n\n" + markdown };
                    }
                }
            } catch (e) {}

            // --- FALLBACK HTML BIASA ---
            try {
                var resHtml = fetch(url, { headers: headers });
                if (!resHtml.ok) throw new Error("HTTP " + resHtml.status);
                var html = resHtml.text();
                var text = cleanHtml(html);
                if (text.length > 10000) text = text.substring(0, 10000) + "... [Dipangkas]";
                return { url: url, content: "## 📄 Konten Utama\n\n**Sumber:** " + url + "\n\n" + text };
            } catch (e) {
                return { url: url, content: "❌ Gagal mengekstrak: " + e.message };
            }
        })
    };
}