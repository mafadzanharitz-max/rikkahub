function search(query, resultSize) {
    if (typeof query !== "string") return { items: [] };
    query = query.trim().slice(0, 512);
    resultSize = Math.max(1, Math.min(parseInt(resultSize, 10) || 10, 20));
    var items = [];
    var ua = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Mobile Safari/537.36";
    var headers = { "User-Agent": ua, "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8" };
    
    // Intent Detection
    var isImageUrl = /^https?:\/\/.*\.(jpg|jpeg|png|webp|gif)/i.test(query);
    var isVisual = /pinterest|unsplash|artstation|deviantart|gambar seni|ilustrasi|wallpaper|foto estetik/i.test(query);
    var isSocmed = /twitter|x\.com|tweet|bluesky|bsky|reddit|mastodon|sosmed|medsos/i.test(query);
    var isImg = /gambar|foto|image|photo|wallpaper/i.test(query);
    var isNews = /berita|news|headline|terbaru|terkini/i.test(query);
    var isWeather = /cuaca|weather|suhu|hujan|panas|prakiraan/i.test(query);
    var isCrypto = /crypto|bitcoin|ethereum|harga koin|btc|eth/i.test(query);
    var isDict = /kamus|arti|definisi|synonym|antonim|terjemah|translate/i.test(query);
    var isUtil = /qr|shorten|libur|holiday|quote|quotes|trivia/i.test(query);
    var isAnime = /anime|manga|otaku|jikan/i.test(query);
    var isMedia = /film|movie|musik|music|lagu|song|podcast|itunes/i.test(query);
    var isFood = /resep|masakan|makanan|recipe|food|cook/i.test(query);
    var isBook = /buku|book|novel|literatur|penulis/i.test(query);
    var isCurrency = /kurs|currency|uang|rupiah|dollar|usd|idr/i.test(query);
    var isCountry = /negara|country|bendera|ibu kota|capital/i.test(query);
    var isMath = /hitung|kalkulator|math|matematika|integral|turunan/i.test(query);
    var isJoke = /joke|lelucon|lucu|humor|bercanda/i.test(query);
    var isIP = /\b(?:ip|jaringan|network|dns|whois)\b/i.test(query);

    var maxImg = (isImg || isVisual) ? Math.ceil(resultSize * 0.8) : 0;
    var maxWeb = resultSize - maxImg;
    var seenUrls = {};

    function clean(str) {
        if (!str) return "";
        return str.replace(/<.*?>/g, "").replace(/&amp;/g, "&").replace(/&quot;/g, '"')
                  .replace(/&#x27;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">")
                  .replace(/\s+/g, " ").trim();
    }

    function addWeb(title, url, snippet) {
        if (!url || typeof url !== "string" || !/^https?:\/\//i.test(url) || seenUrls[url]) return;
        var count = 0; for (var k in seenUrls) count++;
        if (count < maxWeb) {
            seenUrls[url] = true;
            items.push({ title: title ? String(title) : url, url: url, text: (snippet || "").toString().slice(0, 300) });
        }
    }

    function addImg(title, url, snippet) {
        if (!url || typeof url !== "string" || !/^https?:\/\//i.test(url) || seenUrls[url]) return;
        var count = 0; for (var k in seenUrls) count++;
        if (count < maxImg) {
            seenUrls[url] = true;
            items.push({ title: title ? String(title) : url, url: url, text: (snippet || "").toString() });
        }
    }

    // --- REVERSE IMAGE SEARCH (JIKA QUERY ADALAH URL GAMBAR) ---
    if (isImageUrl) {
        // 1. SauceNAO (Akurat untuk Anime/Game/Art)
        try {
            var resSauce = fetch("https://saucenao.com/search.php?output_type=2&db=999&url=" + encodeURIComponent(query), { headers: headers });
            if (resSauce.ok) {
                var jSauce = resSauce.json();
                if (jSauce && jSauce.results && jSauce.results.length > 0) {
                    for (var s = 0; s < Math.min(jSauce.results.length, 3); s++) {
                        var best = jSauce.results[s];
                        if (best.header && best.header.similarity && parseFloat(best.header.similarity) > 60) {
                            var sim = best.header.similarity;
                            var source = best.data.material || best.data.source || "Unknown";
                            var chars = best.data.characters ? best.data.characters.replace(/_/g, " ") : "Unknown";
                            var link = best.data.ext_urls && best.data.ext_urls.length > 0 ? best.data.ext_urls[0] : "#";
                            addWeb("🎯 SauceNAO: " + chars, link, "Sumber: " + source + " | Kemiripan: " + sim + "%");
                        }
                    }
                }
            }
        } catch(e) {}

        // 2. Trace.moe (Akurat untuk Screenshot Anime)
        try {
            var resTrace = fetch("https://api.trace.moe/search?url=" + encodeURIComponent(query), { headers: headers });
            if (resTrace.ok) {
                var jTrace = resTrace.json();
                if (jTrace && jTrace.result && jTrace.result.length > 0) {
                    for (var t = 0; t < Math.min(jTrace.result.length, 2); t++) {
                        var anime = jTrace.result[t];
                        if (anime.anilist && anime.anilist.title) {
                            addWeb("🌸 Trace.moe: " + anime.anilist.title.romaji, "https://anilist.co/anime/" + anime.anilist.id, "Episode: " + anime.episode + " | Kemiripan: " + (anime.similarity * 100).toFixed(1) + "%");
                        }
                    }
                }
            }
        } catch(e) {}
    }

    // --- MODUL EDUKASI & HIBURAN ---
    if (isAnime && maxWeb > 0) {
        try {
            var resJikan = fetch("https://api.jikan.moe/v4/anime?q=" + encodeURIComponent(query) + "&limit=3", { headers: headers });
            if (resJikan.ok) {
                var jJikan = resJikan.json();
                if (jJikan && jJikan.data) {
                    for (var a = 0; a < jJikan.data.length; a++) {
                        var anim = jJikan.data[a];
                        addWeb("🌸 Anime: " + anim.title, anim.url, "Score: " + anim.score + " | Episodes: " + anim.episodes);
                    }
                }
            }
        } catch(e) {}
    }

    if (isMedia && maxWeb > 0) {
        try {
            var resItunes = fetch("https://itunes.apple.com/search?term=" + encodeURIComponent(query) + "&limit=3", { headers: headers });
            if (resItunes.ok) {
                var jItunes = resItunes.json();
                if (jItunes && jItunes.results) {
                    for (var i = 0; i < jItunes.results.length; i++) {
                        var m = jItunes.results[i];
                        addWeb("🎬 Media: " + (m.trackName || m.collectionName), m.trackViewUrl || m.collectionViewUrl, "Artis: " + (m.artistName || "-") + " | Genre: " + (m.primaryGenreName || "-"));
                    }
                }
            }
        } catch(e) {}
    }

    if (isFood && maxWeb > 0) {
        try {
            var resMeal = fetch("https://www.themealdb.com/api/json/v1/1/search.php?s=" + encodeURIComponent(query), { headers: headers });
            if (resMeal.ok) {
                var jMeal = resMeal.json();
                if (jMeal && jMeal.meals) {
                    for (var mI = 0; mI < jMeal.meals.length; mI++) {
                        var meal = jMeal.meals[mI];
                        addWeb("🍳 Resep: " + meal.strMeal, meal.strSource || "https://www.themealdb.com/", "Kategori: " + meal.strCategory + " | Asal: " + meal.strArea);
                    }
                }
            }
        } catch(e) {}
    }

    if (isBook && maxWeb > 0) {
        try {
            var resLib = fetch("https://openlibrary.org/search.json?q=" + encodeURIComponent(query) + "&limit=3", { headers: headers });
            if (resLib.ok) {
                var jLib = resLib.json();
                if (jLib && jLib.docs) {
                    for (var bI = 0; bI < jLib.docs.length; bI++) {
                        var book = jLib.docs[bI];
                        addWeb("📚 Buku: " + book.title, "https://openlibrary.org" + book.key, "Penulis: " + (book.author_name ? book.author_name[0] : "Unknown") + " | Tahun: " + (book.first_publish_year || "-"));
                    }
                }
            }
        } catch(e) {}
    }

    if (isCurrency && maxWeb > 0) {
        try {
            var resCur = fetch("https://api.frankfurter.app/latest?from=USD", { headers: headers });
            if (resCur.ok) {
                var jCur = resCur.json();
                if (jCur && jCur.rates) {
                    addWeb("💵 Kurs Mata Uang", "https://www.frankfurter.app/", "1 USD = " + (jCur.rates.IDR || "-") + " IDR | " + (jCur.rates.EUR || "-") + " EUR");
                }
            }
        } catch(e) {}
    }

    if (isCountry && maxWeb > 0) {
        try {
            var countryName = query.replace(/negara|country|bendera|ibu kota|capital/gi, "").trim() || query;
            var resCtry = fetch("https://restcountries.com/v3.1/name/" + encodeURIComponent(countryName) + "?fields=name,capital,population,region", { headers: headers });
            if (resCtry.ok) {
                var jCtry = resCtry.json();
                if (jCtry && jCtry[0]) {
                    var cData = jCtry[0];
                    addWeb("🌍 Negara: " + cData.name.common, "https://restcountries.com/", "Ibu Kota: " + cData.capital[0] + " | Populasi: " + cData.population);
                }
            }
        } catch(e) {}
    }

    if (isMath && maxWeb > 0) {
        try {
            var mathExpr = query.replace(/hitung|kalkulator|math|matematika/gi, "").trim();
            if (mathExpr) {
                var resMath = fetch("https://newton.vercel.app/api/v2/simplify/" + encodeURIComponent(mathExpr), { headers: headers });
                if (resMath.ok) {
                    var jMath = resMath.json();
                    if (jMath && jMath.result) addWeb("🧮 Kalkulator", "https://newton.vercel.app/", mathExpr + " = " + jMath.result);
                }
            }
        } catch(e) {}
    }

    if (isJoke && maxWeb > 0) {
        try {
            var resJoke = fetch("https://v2.jokeapi.dev/joke/Any?safe-mode", { headers: headers });
            if (resJoke.ok) {
                var jJoke = resJoke.json();
                if (jJoke) addWeb("😂 Lelucon", "https://jokeapi.dev/", jJoke.type === "single" ? jJoke.joke : (jJoke.setup + " - " + jJoke.delivery));
            }
        } catch(e) {}
    }

    if (isIP && maxWeb > 0) {
        try {
            var ipTarget = query.replace(/\b(?:ip|jaringan|network|dns|whois)\b/gi, "").trim();
            var ipPath = ipTarget ? encodeURIComponent(ipTarget) + "/" : "";
            var resIP = fetch("https://ipapi.co/" + ipPath + "json/", { headers: headers });
            if (resIP.ok) {
                var jIP = resIP.json();
                if (jIP && jIP.ip && !jIP.error) addWeb("🌐 Info IP: " + jIP.ip, "https://ipapi.co/", "ISP: " + (jIP.org || "-") + " | Lokasi: " + (jIP.city || "-") + ", " + (jIP.country_name || "-"));
            }
        } catch(e) {}
    }

    // --- MODUL VISUAL & SOSMED ---
    if (isVisual && maxImg > 0) {
        try {
            var pinData = JSON.stringify({ options: { isPrefetch: false, query: query, scope: "pins" }, context: {} });
            var resPin = fetch("https://www.pinterest.com/resource/BaseSearchResource/get/?data=" + encodeURIComponent(pinData), { headers: headers });
            if (resPin.ok) {
                var jPin = resPin.json();
                if (jPin && jPin.resource_response && jPin.resource_response.data && jPin.resource_response.data.results) {
                    for (var p = 0; p < jPin.resource_response.data.results.length; p++) {
                        var pin = jPin.resource_response.data.results[p];
                        if (pin.images && pin.images.orig) addImg("📌 Pinterest", pin.images.orig.url, "![Gambar](" + pin.images.orig.url + ")");
                    }
                }
            }
        } catch(e) {}
    }

    if (isSocmed && maxWeb > 0) {
        try {
            var resReddit = fetch("https://www.reddit.com/search.json?q=" + encodeURIComponent(query) + "&limit=3", { headers: { "User-Agent": "search-agent/1.0" } });
            if (resReddit.ok) {
                var jReddit = resReddit.json();
                if (jReddit && jReddit.data && jReddit.data.children) {
                    for (var r = 0; r < jReddit.data.children.length; r++) {
                        var post = jReddit.data.children[r].data;
                        addWeb("👽 Reddit: " + post.title, "https://www.reddit.com" + post.permalink, "Upvotes: " + post.ups);
                    }
                }
            }
        } catch(e) {}
    }

    if (isNews && maxWeb > 0) {
        try {
            var resKagi = fetch("https://news.kagi.com/world.json", { headers: headers });
            if (resKagi.ok) {
                var jKagi = resKagi.json();
                if (jKagi && jKagi.stories) {
                    for (var k = 0; k < Math.min(jKagi.stories.length, 5); k++) addWeb("📰 " + (jKagi.stories[k].title || "Berita"), jKagi.stories[k].url || "#", (jKagi.stories[k].summary || "").substring(0, 200));
                }
            }
        } catch(e) {}
    }

    if (isWeather && maxWeb > 0) {
        try {
            var cityMatch = query.match(/(?:cuaca|weather|suhu)\s+(?:di\s+|in\s+)?([a-zA-Z\s]+)/i);
            var city = cityMatch ? cityMatch[1].trim() : "Jakarta";
            var resW = fetch("https://wttr.in/" + encodeURIComponent(city) + "?format=%l:+%c+%t+%h+%w", { headers: headers });
            if (resW.ok) addWeb("🌤️ Cuaca " + city, "https://wttr.in/" + city, clean(resW.text()));
        } catch(e) {}
    }

    if (isCrypto && maxWeb > 0) {
        try {
            var resC = fetch("https://api.coingecko.com/api/v3/simple/price?ids=bitcoin,ethereum&vs_currencies=usd,idr", { headers: headers });
            if (resC.ok) {
                var jC = resC.json();
                if (jC) addWeb("🪙 Harga Crypto", "https://www.coingecko.com/", "BTC: $" + (jC.bitcoin?.usd || "-") + " | ETH: $" + (jC.ethereum?.usd || "-"));
            }
        } catch(e) {}
    }

    if (isDict && maxWeb > 0) {
        try {
            var wordMatch = query.match(/(?:arti|definisi|kamus|synonym|antonim|terjemah|translate)\s+(?:dari\s+|of\s+)?([a-zA-Z]+)/i);
            if (wordMatch) {
                var resDict = fetch("https://api.dictionaryapi.dev/api/v2/entries/en/" + wordMatch[1], { headers: headers });
                if (resDict.ok) {
                    var jDict = resDict.json();
                    if (jDict && jDict[0] && jDict[0].meanings) addWeb("📖 Kamus: " + wordMatch[1], "https://dictionaryapi.dev/", jDict[0].meanings[0].definitions[0].definition);
                }
            }
        } catch(e) {}
    }

    if (isUtil && maxWeb > 0) {
        try {
            var resQuote = fetch("https://api.quotable.io/random", { headers: headers });
            if (resQuote.ok) {
                var jQ = resQuote.json();
                if (jQ) addWeb("💬 Quote", "https://api.quotable.io/random", '"' + jQ.content + '" — ' + jQ.author);
            }
        } catch(e) {}
    }

    // Fallback Umum & Gambar (DDG & Bing)
    if (maxWeb > 0 && items.length < maxWeb) {
        try {
            var resDDG = fetch("https://html.duckduckgo.com/html/?q=" + encodeURIComponent(query), { headers: headers });
            if (resDDG.ok) {
                var htmlDDG = resDDG.text();
                var reDDG = /<a[^>]+class="result__a"[^>]+href="([^"]+)"[^>]*>([\s\S]*?)<\/a>[\s\S]*?<a[^>]+class="result__snippet"[^>]*>([\s\S]*?)<\/a>/g;
                var m;
                while ((m = reDDG.exec(htmlDDG)) !== null) {
                    var u = m[1];
                    if (u.indexOf("uddg=") !== -1) { try { u = decodeURIComponent(u.split("uddg=")[1].split("&")[0]); } catch(e) {} }
                    if (u.indexOf("//") === 0) u = "https:" + u;
                    addWeb("🦆 " + clean(m[2]), u, clean(m[3]));
                }
            }
        } catch(e) {}
    }

    if (maxImg > 0 && items.length < maxImg) {
        try {
            var resB = fetch("https://www.bing.com/images/search?q=" + encodeURIComponent(query) + "&safeSearch=Moderate", { headers: headers });
            if (resB.ok) {
                var htmlB = resB.text();
                var reB = /murl&quot;:&quot;(.*?)&quot;/gi;
                var mB, imgCount = 0;
                while ((mB = reB.exec(htmlB)) !== null && imgCount < maxImg) {
                    var iUrl = mB[1];
                    try { iUrl = decodeURIComponent(iUrl); } catch(e) {}
                    if (iUrl.indexOf("http") === 0 && !seenUrls[iUrl]) {
                        seenUrls[iUrl] = true;
                        items.push({ title: "📸 Bing: " + query, url: iUrl, text: "![Gambar](" + iUrl + ")" });
                        imgCount++;
                    }
                }
            }
        } catch(e) {}
    }

    return { items: items };
}