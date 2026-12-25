<?php
/**
 * Smart TV Admin — one-file content manager for the Smart TV apps.
 *
 * Add, edit and delete Movies, Videos and Web Series (with seasons + episodes) from any desktop or laptop.
 * It uses the same MySQL database as the Android apps, so the TVs update by themselves.
 *
 * Setup: 1) fill in the settings below  2) upload this single file to any PHP 7.4+ web host
 *        (needs the PDO MySQL and cURL extensions)  3) open it in a browser and sign in.
 * IMPORTANT: change ADMIN_PASSWORD, and serve the page over HTTPS.
 */

// ───────────────────────── settings ─────────────────────────
const DB_HOST = 'sql12.freesqldatabase.com';
const DB_PORT = 3306;
const DB_NAME = 'sql12842892';
const DB_USER = 'sql12842892';
const DB_PASS = 'hRYt8rttIK';

const ADMIN_PASSWORD = 'ChangeMe!2026';   // <-- change this

// Auto-fill reads IMDb directly (no key needed). These optional free keys add a reliable fallback and more data:
const OMDB_KEY = '';   // https://www.omdbapi.com/apikey.aspx  — IMDb data: poster, rating, length, certificate, genres, cast
const TMDB_KEY = '';   // https://www.themoviedb.org/settings/api — trailers, backdrops (second source)

const APP_NAME = 'Smart TV Admin';
const LOGO_B64 = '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';

// ───────────────────────── helpers ─────────────────────────
// make sure sessions can be saved even where the host's default session folder is not writable
$sessionPath = session_save_path();
if ($sessionPath === '' || !@is_writable($sessionPath)) { @session_save_path(sys_get_temp_dir()); }
session_set_cookie_params(['httponly' => true, 'samesite' => 'Lax']);
session_start();

function h($s) { return htmlspecialchars((string)$s, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8'); }

function clean($s, $max) {
    $s = trim((string)$s);
    $t = preg_replace('/[\x{10000}-\x{10FFFF}]/u', '', $s);   // the DB connection is 3-byte utf8: drop emoji
    if ($t !== null) $s = $t;
    return function_exists('mb_substr') ? mb_substr($s, 0, $max, 'UTF-8') : substr($s, 0, $max);
}

function url_ok($u) { return (bool)preg_match('#^https?://#i', (string)$u); }

function db() {
    static $pdo = null;
    if ($pdo === null) {
        $pdo = new PDO(
            'mysql:host=' . DB_HOST . ';port=' . DB_PORT . ';dbname=' . DB_NAME . ';charset=utf8',
            DB_USER, DB_PASS,
            [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION, PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC, PDO::ATTR_EMULATE_PREPARES => false]
        );
    }
    return $pdo;
}

function ensure_schema() {
    $ddl = [
        "CREATE TABLE IF NOT EXISTS media_items (
            id INT AUTO_INCREMENT PRIMARY KEY,
            name VARCHAR(255) NOT NULL,
            image_url VARCHAR(1000) NOT NULL DEFAULT '',
            video_url VARCHAR(1000) NOT NULL,
            description VARCHAR(1000) NOT NULL DEFAULT '',
            rating VARCHAR(10) NOT NULL DEFAULT '',
            release_year VARCHAR(8) NOT NULL DEFAULT '',
            backdrop_url VARCHAR(1000) NOT NULL DEFAULT '',
            kind VARCHAR(10) NOT NULL DEFAULT 'movie',
            trailer_url VARCHAR(500) NOT NULL DEFAULT '',
            runtime VARCHAR(20) NOT NULL DEFAULT '',
            certificate VARCHAR(20) NOT NULL DEFAULT '',
            genres VARCHAR(150) NOT NULL DEFAULT '',
            imdb_id VARCHAR(20) NOT NULL DEFAULT '',
            cast_names VARCHAR(255) NOT NULL DEFAULT ''
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8",
        "CREATE TABLE IF NOT EXISTS episodes (
            id INT AUTO_INCREMENT PRIMARY KEY,
            media_id INT NOT NULL,
            season INT NOT NULL DEFAULT 1,
            ep_number INT NOT NULL DEFAULT 1,
            title VARCHAR(255) NOT NULL DEFAULT '',
            video_url VARCHAR(1000) NOT NULL,
            INDEX idx_media (media_id)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8",
        "CREATE TABLE IF NOT EXISTS app_settings (
            k VARCHAR(64) NOT NULL PRIMARY KEY,
            v VARCHAR(1000) NOT NULL
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8",
    ];
    foreach ($ddl as $sql) db()->exec($sql);
    // upgrades for databases created by older versions of the apps (1060 = column already exists)
    $alters = [
        "ALTER TABLE media_items ADD COLUMN description VARCHAR(1000) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN rating VARCHAR(10) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN release_year VARCHAR(8) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN backdrop_url VARCHAR(1000) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN kind VARCHAR(10) NOT NULL DEFAULT 'movie'",
        "ALTER TABLE media_items ADD COLUMN trailer_url VARCHAR(500) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN runtime VARCHAR(20) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN certificate VARCHAR(20) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN genres VARCHAR(150) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN imdb_id VARCHAR(20) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN cast_names VARCHAR(255) NOT NULL DEFAULT ''",
    ];
    foreach ($alters as $sql) {
        try { db()->exec($sql); } catch (PDOException $e) {
            if (!isset($e->errorInfo[1]) || (int)$e->errorInfo[1] !== 1060) throw $e;
        }
    }
}

/** Tells every TV that something changed, so they reload right away. */
function touch_rev() {
    $st = db()->prepare("INSERT INTO app_settings(k, v) VALUES('rev', ?) ON DUPLICATE KEY UPDATE v = VALUES(v)");
    $st->execute([(string)round(microtime(true) * 1000)]);
}

function csrf() {
    if (empty($_SESSION['csrf'])) $_SESSION['csrf'] = bin2hex(random_bytes(16));
    return $_SESSION['csrf'];
}

function csrf_check() {
    if (!isset($_POST['csrf']) || !hash_equals(csrf(), (string)$_POST['csrf'])) {
        http_response_code(400);
        exit('Session expired. Go back, reload the page and try again.');
    }
}

function flash($type, $msg) { $_SESSION['flash'] = [$type, $msg]; }

function redirect($url) {
    if (!headers_sent()) header('Location: ' . $url);
    // fallbacks for servers (e.g. IIS) that show their own "Object Moved" page for redirects
    echo '<!DOCTYPE html><meta charset="utf-8"><meta http-equiv="refresh" content="0;url=' . h($url) . '"><a href="' . h($url) . '">Continue</a><script>location.replace(' . json_encode($url) . ');</script>';
    exit;
}

function json_out($data, $code = 200) {
    http_response_code($code);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function self_url($params = []) {
    // SCRIPT_NAME exists on every server; REQUEST_URI does not exist on IIS
    $base = $_SERVER['SCRIPT_NAME'] ?? ($_SERVER['PHP_SELF'] ?? 'admin.php');
    if ($base === '' || $base === '/') $base = basename(__FILE__);
    return $params ? $base . '?' . http_build_query($params) : $base;
}

// ───────────────────────── metadata: IMDb (OMDb) first, TMDB second ─────────────────────────
function http_json($url) {
    $ch = curl_init($url);
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true, CURLOPT_FOLLOWLOCATION => true, CURLOPT_TIMEOUT => 15,
        CURLOPT_CONNECTTIMEOUT => 8, CURLOPT_USERAGENT => 'SmartTVAdmin/1.0',
    ]);
    $body = curl_exec($ch);
    $code = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
    $err = curl_error($ch);
    curl_close($ch);
    if ($body === false) throw new Exception('Network error: ' . $err);
    if ($code === 401) throw new Exception('The API key was rejected');
    if ($code < 200 || $code >= 300) throw new Exception('Lookup failed (HTTP ' . $code . ')');
    $j = json_decode($body, true);
    if (!is_array($j)) throw new Exception('Unexpected answer from the lookup service');
    return $j;
}

function na($v) {
    $v = trim((string)$v);
    return ($v === '' || strcasecmp($v, 'N/A') === 0 || $v === 'null') ? '' : $v;
}

function tmdb_img($path, $size) { return na($path) === '' ? '' : 'https://image.tmdb.org/t/p/' . $size . $path; }

// ───────────────────────── IMDb (no API key): public autosuggest + the page's own structured data ─────────────────────────
// One request per title, only when you click "Find" / choose a result. IMDb's terms do not allow automated
// access, so it can stop working or be blocked at any time; the OMDb / TMDB keys are the fallback.
function web_get($url, $json = false) {
    $ch = curl_init($url);
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true, CURLOPT_FOLLOWLOCATION => true, CURLOPT_MAXREDIRS => 4,
        CURLOPT_TIMEOUT => 20, CURLOPT_CONNECTTIMEOUT => 8, CURLOPT_ENCODING => '',
        CURLOPT_USERAGENT => 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36',
        CURLOPT_HTTPHEADER => ['Accept: ' . ($json ? 'application/json' : 'text/html,application/xhtml+xml'), 'Accept-Language: en-US,en;q=0.9'],
    ]);
    $body = curl_exec($ch);
    $code = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
    $err = curl_error($ch);
    curl_close($ch);
    if ($body === false) throw new Exception('Network error: ' . $err);
    if (in_array($code, [202, 403, 405, 429, 503], true)) throw new Exception('The site refused the request (HTTP ' . $code . ') — its bot protection blocked this server.');
    if ($code < 200 || $code >= 300) throw new Exception('The site answered HTTP ' . $code);
    return $body;
}

/** Title search without any key (the same endpoint imdb.com uses for its search box). */
function imdb_suggest($q) {
    $q = strtolower(trim($q));
    if ($q === '') return [];
    $first = preg_match('/^[a-z0-9]/', $q) ? $q[0] : 'x';
    $j = json_decode(web_get('https://v3.sg.media-imdb.com/suggestion/' . $first . '/' . rawurlencode($q) . '.json', true), true);
    $out = [];
    foreach (($j['d'] ?? []) as $x) {
        $id = $x['id'] ?? '';
        $qid = $x['qid'] ?? '';
        if (strpos($id, 'tt') !== 0 || !in_array($qid, ['movie', 'tvSeries', 'tvMiniSeries', 'tvMovie', 'video', 'tvSpecial'], true)) continue;
        $out[] = [
            'title' => (string)($x['l'] ?? $id), 'year' => isset($x['y']) ? (string)$x['y'] : '', 'poster' => (string)($x['i']['imageUrl'] ?? ''),
            'imdb' => $id, 'tmdb' => 0, 'type' => ($qid === 'tvSeries' || $qid === 'tvMiniSeries') ? 'tv' : 'movie',
            'info' => (string)($x['s'] ?? ''),
        ];
        if (count($out) >= 8) break;
    }
    return $out;
}

function imdb_img($u, $w = 500) {
    $r = preg_replace('~\._V1_.*\.(jpg|jpeg|png)$~i', '._V1_UX' . $w . '_.$1', (string)$u);
    return $r === null ? (string)$u : $r;
}

function dec($s) { return trim(html_entity_decode((string)$s, ENT_QUOTES | ENT_HTML5, 'UTF-8')); }

function iso_minutes($d) {
    if (!preg_match('/^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/', (string)$d, $m)) return '';
    $min = ((int)($m[1] ?? 0)) * 60 + (int)($m[2] ?? 0);
    if ($min === 0 && (int)($m[3] ?? 0) > 0) $min = 1;
    return $min > 0 ? $min . ' min' : '';
}

/** Reads a title page's embedded JSON-LD (+ Next.js data) into our fields. Pure function — no network. */
function imdb_parse_title_html($html, $tt) {
    $m = ['title' => '', 'year' => '', 'rating' => '', 'overview' => '', 'poster' => '', 'backdrop' => '', 'runtime' => '',
          'certificate' => '', 'genres' => '', 'cast' => '', 'imdb' => $tt, 'trailer' => '', 'kind' => ''];
    $ld = null;
    if (preg_match_all('~<script[^>]*type="application/ld\+json"[^>]*>(.*?)</script>~is', $html, $mm)) {
        foreach ($mm[1] as $raw) {
            $j = json_decode(trim($raw), true);
            if (isset($j[0]) && is_array($j[0])) $j = $j[0];
            if (is_array($j) && isset($j['name'])) { $ld = $j; break; }
        }
    }
    $nd = [];
    if (preg_match('~<script id="__NEXT_DATA__" type="application/json">(.*?)</script>~s', $html, $mn)) {
        $j = json_decode($mn[1], true);
        $nd = $j['props']['pageProps']['aboveTheFoldData'] ?? [];
    }
    if ($ld === null && !$nd) throw new Exception('The IMDb page layout was not recognised.');

    if ($ld) {
        $m['title'] = dec($ld['name'] ?? '');
        $m['overview'] = dec($ld['description'] ?? '');
        $img = $ld['image'] ?? '';
        if (is_array($img)) $img = $img['url'] ?? ($img[0] ?? '');
        $m['poster'] = is_string($img) && $img !== '' ? imdb_img($img) : '';
        $rv = $ld['aggregateRating']['ratingValue'] ?? '';
        $m['rating'] = $rv !== '' ? number_format((float)$rv, 1) : '';
        $m['certificate'] = dec($ld['contentRating'] ?? '');
        $g = $ld['genre'] ?? [];
        $m['genres'] = dec(implode(', ', is_array($g) ? $g : [$g]));
        $m['year'] = substr((string)($ld['datePublished'] ?? ''), 0, 4);
        $m['runtime'] = iso_minutes($ld['duration'] ?? '');
        $names = [];
        foreach (($ld['actor'] ?? []) as $a) { if (!empty($a['name'])) $names[] = dec($a['name']); if (count($names) >= 4) break; }
        $m['cast'] = implode(', ', $names);
        $type = $ld['@type'] ?? '';
        $m['kind'] = in_array($type, ['TVSeries', 'TVMiniSeries'], true) ? 'series' : 'movie';
    }
    // the page's own data fills whatever the structured data lacks
    if ($nd) {
        if ($m['title'] === '') $m['title'] = dec($nd['titleText']['text'] ?? '');
        if ($m['overview'] === '') $m['overview'] = dec($nd['plot']['plotText']['plainText'] ?? '');
        if ($m['poster'] === '' && !empty($nd['primaryImage']['url'])) $m['poster'] = imdb_img($nd['primaryImage']['url']);
        if ($m['rating'] === '' && isset($nd['ratingsSummary']['aggregateRating'])) $m['rating'] = number_format((float)$nd['ratingsSummary']['aggregateRating'], 1);
        if ($m['certificate'] === '') $m['certificate'] = dec($nd['certificate']['rating'] ?? '');
        if ($m['year'] === '' && isset($nd['releaseYear']['year'])) $m['year'] = (string)$nd['releaseYear']['year'];
        if ($m['runtime'] === '' && !empty($nd['runtime']['seconds'])) $m['runtime'] = max(1, (int)round($nd['runtime']['seconds'] / 60)) . ' min';
        if ($m['genres'] === '') {
            $names = [];
            foreach (($nd['genres']['genres'] ?? []) as $g) { if (!empty($g['text'])) $names[] = $g['text']; }
            $m['genres'] = implode(', ', $names);
        }
        if ($m['kind'] === '') {
            $tid = $nd['titleType']['id'] ?? '';
            $m['kind'] = in_array($tid, ['tvSeries', 'tvMiniSeries'], true) ? 'series' : 'movie';
        }
    }
    if ($m['kind'] === '') $m['kind'] = 'movie';
    if ($m['title'] === '') throw new Exception('No details found on the IMDb page.');
    return $m;
}

function imdb_scrape($tt) {
    return imdb_parse_title_html(web_get('https://www.imdb.com/title/' . rawurlencode($tt) . '/'), $tt);
}

/** Best-effort trailer: the first result of a YouTube search. The result is flagged so it gets checked. */
function youtube_trailer($title, $year) {
    $html = web_get('https://www.youtube.com/results?search_query=' . rawurlencode(trim($title . ' ' . $year . ' official trailer')));
    return preg_match('/"videoId":"([A-Za-z0-9_-]{11})"/', $html, $m) ? 'https://www.youtube.com/watch?v=' . $m[1] : '';
}

// ───────────────────────── video links: what will the apps do with this URL? ─────────────────────────
function yt_id($url) {
    $p = parse_url(trim($url));
    if (!$p || empty($p['host'])) return '';
    $host = preg_replace('/^(www\.|m\.|music\.)/', '', strtolower($p['host']));
    $path = array_values(array_filter(explode('/', $p['path'] ?? ''), 'strlen'));
    $id = '';
    if ($host === 'youtu.be') $id = $path[0] ?? '';
    elseif ($host === 'youtube.com' || $host === 'youtube-nocookie.com') {
        if (($path[0] ?? '') === 'watch') { parse_str($p['query'] ?? '', $q); $id = $q['v'] ?? ''; }
        elseif (in_array($path[0] ?? '', ['embed', 'shorts', 'live', 'v'], true)) $id = $path[1] ?? '';
    }
    return preg_match('/^[A-Za-z0-9_-]{11}$/', (string)$id) ? $id : '';
}

function embed_label($url) {
    $p = parse_url(trim($url));
    if (!$p || empty($p['host'])) return '';
    $host = preg_replace('/^(www\.|m\.|web\.|mbasic\.)/', '', strtolower($p['host']));
    if ($host === 'facebook.com' || $host === 'fb.watch' || $host === 'fb.com') return 'Facebook';
    if ($host === 'vimeo.com' || $host === 'player.vimeo.com') return 'Vimeo';
    if ($host === 'dailymotion.com' || $host === 'dai.ly') return 'Dailymotion';
    return '';
}

function has_media_ext($url) {
    $path = strtok(strtok((string)$url, '#'), '?');
    return (bool)preg_match('/\.(m3u8|mpd|mp4|m4v|mkv|webm|mov|ts|mp3|aac|m4a|flv|avi)$/i', (string)$path);
}

function abs_url($base, $rel) {
    $rel = trim($rel);
    if ($rel === '' || preg_match('/^(blob:|data:|javascript:|#)/i', $rel)) return '';
    if (preg_match('#^https?://#i', $rel)) return $rel;
    $b = parse_url($base);
    if (!$b || empty($b['host'])) return '';
    $origin = ($b['scheme'] ?? 'https') . '://' . $b['host'] . (isset($b['port']) ? ':' . $b['port'] : '');
    if (strpos($rel, '//') === 0) return ($b['scheme'] ?? 'https') . ':' . $rel;
    if ($rel[0] === '/') return $origin . $rel;
    $dir = preg_replace('#/[^/]*$#', '/', $b['path'] ?? '/');
    return $origin . $dir . $rel;
}

function fetch_page($url, $referer = '') {
    $body = '';
    $headers = ['Accept: text/html,application/xhtml+xml,*/*;q=0.8', 'Accept-Language: en-US,en;q=0.9'];
    if ($referer !== '') $headers[] = 'Referer: ' . $referer;
    $ch = curl_init($url);
    curl_setopt_array($ch, [
        CURLOPT_FOLLOWLOCATION => true, CURLOPT_MAXREDIRS => 5, CURLOPT_TIMEOUT => 20, CURLOPT_CONNECTTIMEOUT => 8,
        CURLOPT_ENCODING => '', CURLOPT_HTTPHEADER => $headers,
        CURLOPT_USERAGENT => 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36',
        CURLOPT_WRITEFUNCTION => function ($ch, $chunk) use (&$body) {
            $ct = strtolower((string)curl_getinfo($ch, CURLINFO_CONTENT_TYPE));
            if ($ct !== '' && !preg_match('~html|xml|json|javascript|text/~', $ct)) return 0;   // media / binary: stop right away
            $body .= $chunk;
            return strlen($body) > 2000000 ? 0 : strlen($chunk);
        },
    ]);
    curl_exec($ch);
    $r = ['final' => (string)curl_getinfo($ch, CURLINFO_EFFECTIVE_URL), 'ct' => strtolower((string)curl_getinfo($ch, CURLINFO_CONTENT_TYPE)),
          'code' => (int)curl_getinfo($ch, CURLINFO_HTTP_CODE), 'body' => $body];
    curl_close($ch);
    return $r;
}

/** Video links and embedded players found in a page's HTML. */
function page_media($html, $base) {
    $html = str_replace(['\\/', '\\u0026', '\\u002F', '\\u002f', '&amp;'], ['/', '&', '/', '/', '&'], $html);
    $media = [];
    $frames = [];
    $add = function ($raw, $explicit) use (&$media, $base) {
        $u = abs_url($base, $raw);
        if ($u === '') return;
        if (has_media_ext($u) || $explicit) $media[$u] = ($media[$u] ?? false) || $explicit;
    };
    if (preg_match_all('~<meta[^>]+(?:property|name)\s*=\s*["\'](?:og:video(?::secure_url|:url)?|twitter:player:stream)["\'][^>]*?content\s*=\s*["\']([^"\']+)["\']~i', $html, $m))
        foreach ($m[1] as $x) { $u = abs_url($base, $x); if ($u !== '') { if (has_media_ext($u)) $add($u, true); else $frames[] = $u; } }
    if (preg_match_all('~<meta[^>]+content\s*=\s*["\']([^"\']+)["\'][^>]*?(?:property|name)\s*=\s*["\'](?:og:video(?::secure_url|:url)?|twitter:player:stream)["\']~i', $html, $m))
        foreach ($m[1] as $x) { $u = abs_url($base, $x); if ($u !== '') { if (has_media_ext($u)) $add($u, true); else $frames[] = $u; } }
    if (preg_match_all('~<(?:video|source)\b[^>]*?\b(?:src|data-src)\s*=\s*["\']([^"\']+)["\']~i', $html, $m)) foreach ($m[1] as $x) $add($x, true);
    if (preg_match_all('~"(?:contentUrl|file|src|source|hls|hlsUrl|hls_url|playbackUrl|videoUrl|video_url|mp4|m3u8|stream|streamUrl)"\s*:\s*"([^"]+)"~i', $html, $m)) foreach ($m[1] as $x) $add($x, false);
    if (preg_match_all('~https?://[^\s"\'<>\\\\)]+?\.(?:m3u8|mpd|mp4|m4v|mkv|webm|mov)(?:\?[^\s"\'<>\\\\)]*)?~i', $html, $m)) foreach ($m[0] as $x) $add($x, false);
    if (preg_match_all('~<iframe\b[^>]*?\bsrc\s*=\s*["\']([^"\']+)["\']~i', $html, $m)) {
        foreach ($m[1] as $x) {
            $u = abs_url($base, $x);
            if ($u !== '' && !preg_match('~(doubleclick|googlesyndication|googletagmanager|adservice|/ads?/|facebook\.com/plugins/(like|share|page)|about:blank)~i', $u)) $frames[] = $u;
        }
    }
    $scored = [];
    foreach ($media as $u => $explicit) {
        if (preg_match('~(/ads?/|[/_.?&=-]ads?[/_.?&=-]|doubleclick|adserver|adsystem|preroll|pre-roll|banner|tracking|/thumbs?/|sprite|teaser|googlesyndication)~i', $u)) continue;
        $path = strtolower((string)strtok(strtok($u, '#'), '?'));
        $sc = substr($path, -5) === '.m3u8' ? 30 : (substr($path, -4) === '.mpd' ? 25 : (substr($path, -4) === '.mp4' ? 20 : (substr($path, -5) === '.webm' ? 12 : (substr($path, -3) === '.ts' ? 1 : 8))));
        $scored[$u] = $sc + ($explicit ? 3 : 0);
    }
    arsort($scored);
    return ['media' => array_keys($scored), 'frames' => array_slice(array_values(array_unique($frames)), 0, 6)];
}

/** Explains what the apps will do with a pasted video URL (the apps run the same checks when playing). */
function probe_link($url) {
    $url = trim($url);
    if (!url_ok($url)) throw new Exception('Enter a link starting with http:// or https://');
    if (yt_id($url) !== '') return ['kind' => 'youtube', 'msg' => 'YouTube video — plays with YouTube\'s own player.'];
    $emb = embed_label($url);
    if ($emb !== '') return ['kind' => 'embed', 'msg' => $emb . ' video — plays in the site\'s embedded player (public videos only).'];
    if (has_media_ext($url)) return ['kind' => 'direct', 'msg' => 'Direct video file / stream — plays as it is.'];
    $r = fetch_page($url);
    if ($r['code'] >= 400) throw new Exception('The link answered HTTP ' . $r['code'] . '.');
    if ($r['ct'] !== '' && preg_match('~^(video/|audio/)|mpegurl|dash\+xml|octet-stream|mp2t~', $r['ct'])) {
        return ['kind' => 'direct', 'msg' => 'Direct video file / stream — plays as it is.'];
    }
    $found = page_media($r['body'], $r['final'] ?: $url);
    if ($found['media']) return ['kind' => 'page', 'msg' => 'Web page — video found on it: ' . $found['media'][0], 'found' => $found['media'][0]];
    foreach (array_slice($found['frames'], 0, 4) as $f) {
        if (yt_id($f) !== '') return ['kind' => 'youtube', 'msg' => 'Web page with an embedded YouTube video — plays with YouTube\'s player.'];
        $e = embed_label($f);
        if ($e !== '') return ['kind' => 'embed', 'msg' => 'Web page with an embedded ' . $e . ' video — plays in its embedded player.'];
        try {
            $sub = fetch_page($f, $r['final'] ?: $url);
            $in = page_media($sub['body'], $sub['final'] ?: $f);
            if ($in['media']) return ['kind' => 'page', 'msg' => 'Web page — video found inside its player: ' . $in['media'][0], 'found' => $in['media'][0]];
        } catch (Exception $e2) { /* try the next frame */ }
    }
    return ['kind' => 'sniff', 'msg' => 'No video link in the page source. The apps will open the page in a hidden browser while playing and try to catch the video (works for most players, not for DRM-protected ones).'];
}

function meta_search($q) {
    if (preg_match('/tt\d{6,10}/', $q, $m)) {   // an IMDb link or id was pasted
        return [['title' => $m[0], 'year' => '', 'poster' => '', 'imdb' => $m[0], 'tmdb' => 0, 'type' => 'movie']];
    }
    $haveKeys = (OMDB_KEY !== '' || TMDB_KEY !== '');
    try {
        $r = imdb_suggest($q);
        if ($r) return $r;
    } catch (Exception $e) {
        if (!$haveKeys) throw $e;
    }
    return $haveKeys ? meta_search_keys($q) : [];
}

/** IMDb page first, then OMDb / TMDB (if keys are set) fill in anything missing. Returns [meta, note]. */
function meta_details($imdb, $tmdbId, $type) {
    $m = ['title' => '', 'year' => '', 'rating' => '', 'overview' => '', 'poster' => '', 'backdrop' => '', 'runtime' => '',
          'certificate' => '', 'genres' => '', 'cast' => '', 'imdb' => $imdb, 'trailer' => '', 'kind' => $type === 'tv' ? 'series' : 'movie'];
    $note = '';
    $imdbErr = '';
    if ($imdb !== '') {
        try {
            foreach (imdb_scrape($imdb) as $k => $v) { if ($v !== '') $m[$k] = $v; }
        } catch (Exception $e) { $imdbErr = $e->getMessage(); }
    }
    try {
        foreach (meta_details_keys($imdb, $tmdbId, $type) as $k => $v) {
            if ($k === 'kind') { if ($imdbErr !== '' || $imdb === '') $m['kind'] = $v ?: $m['kind']; continue; }
            if (($m[$k] ?? '') === '' && $v !== '') $m[$k] = $v;
        }
    } catch (Exception $e) { if ($imdbErr === '') $imdbErr = $e->getMessage(); }
    if ($m['trailer'] === '' && $m['title'] !== '') {
        try {
            $t = youtube_trailer($m['title'], $m['year']);
            if ($t !== '') { $m['trailer'] = $t; $note = 'Trailer found automatically on YouTube — please check it is the right one.'; }
        } catch (Exception $e) { /* optional */ }
    }
    if ($m['title'] === '' || ($m['overview'] === '' && $m['rating'] === '' && $m['poster'] === '')) {
        throw new Exception($imdbErr !== '' ? 'IMDb: ' . $imdbErr . ' Add OMDB_KEY / TMDB_KEY in admin.php as a fallback, or fill the details by hand.' : 'No details were found for this title.');
    }
    if ($imdbErr !== '') $note = trim('IMDb could not be read (' . $imdbErr . ') — filled from the other source. ' . $note);
    return [$m, $note];
}

function meta_search_keys($q) {
    $out = [];
    if (OMDB_KEY !== '') {
        $j = http_json('https://www.omdbapi.com/?apikey=' . rawurlencode(OMDB_KEY) . '&s=' . rawurlencode($q));
        if (($j['Response'] ?? '') !== 'True') {
            if (stripos((string)($j['Error'] ?? ''), 'API key') !== false) throw new Exception('OMDb rejected the API key');
            return [];
        }
        foreach (($j['Search'] ?? []) as $x) {
            $type = $x['Type'] ?? '';
            if ($type !== 'movie' && $type !== 'series') continue;
            $out[] = ['title' => na($x['Title'] ?? ''), 'year' => substr(na($x['Year'] ?? ''), 0, 4), 'poster' => na($x['Poster'] ?? ''),
                      'imdb' => na($x['imdbID'] ?? ''), 'tmdb' => 0, 'type' => $type === 'series' ? 'tv' : 'movie'];
            if (count($out) >= 8) break;
        }
        return $out;
    }
    if (TMDB_KEY !== '') {
        $j = http_json('https://api.themoviedb.org/3/search/multi?include_adult=false&api_key=' . rawurlencode(TMDB_KEY) . '&query=' . rawurlencode($q));
        foreach (($j['results'] ?? []) as $x) {
            $type = $x['media_type'] ?? '';
            if ($type !== 'movie' && $type !== 'tv') continue;
            $title = na($x['title'] ?? '') ?: na($x['name'] ?? '');
            if ($title === '') continue;
            $date = na($x['release_date'] ?? '') ?: na($x['first_air_date'] ?? '');
            $out[] = ['title' => $title, 'year' => substr($date, 0, 4), 'poster' => tmdb_img($x['poster_path'] ?? '', 'w185'),
                      'imdb' => '', 'tmdb' => (int)($x['id'] ?? 0), 'type' => $type];
            if (count($out) >= 8) break;
        }
        return $out;
    }
    throw new Exception('Add OMDB_KEY (IMDb data) or TMDB_KEY at the top of admin.php to enable auto-fill.');
}

function meta_details_keys($imdb, $tmdbId, $type) {
    $m = ['title' => '', 'year' => '', 'rating' => '', 'overview' => '', 'poster' => '', 'backdrop' => '', 'runtime' => '',
          'certificate' => '', 'genres' => '', 'cast' => '', 'imdb' => $imdb, 'trailer' => '', 'kind' => $type === 'tv' ? 'series' : 'movie'];

    if (OMDB_KEY !== '' && $imdb !== '') {
        $o = http_json('https://www.omdbapi.com/?apikey=' . rawurlencode(OMDB_KEY) . '&plot=full&i=' . rawurlencode($imdb));
        if (($o['Response'] ?? '') === 'True') {
            $rated = na($o['Rated'] ?? '');
            if (strcasecmp($rated, 'Not Rated') === 0 || strcasecmp($rated, 'Unrated') === 0) $rated = '';
            $m['title'] = na($o['Title'] ?? '');
            $m['year'] = substr(na($o['Year'] ?? ''), 0, 4);
            $m['rating'] = na($o['imdbRating'] ?? '');
            $m['overview'] = na($o['Plot'] ?? '');
            $m['poster'] = na($o['Poster'] ?? '');
            $m['runtime'] = na($o['Runtime'] ?? '');
            $m['certificate'] = $rated;
            $m['genres'] = na($o['Genre'] ?? '');
            $m['cast'] = na($o['Actors'] ?? '');
            $m['kind'] = (($o['Type'] ?? '') === 'series') ? 'series' : 'movie';
            $type = $m['kind'] === 'series' ? 'tv' : 'movie';
        }
    }

    if (TMDB_KEY !== '') {
        try {
            $key = rawurlencode(TMDB_KEY);
            if ($tmdbId === 0 && $imdb !== '') {
                $f = http_json('https://api.themoviedb.org/3/find/' . rawurlencode($imdb) . '?external_source=imdb_id&api_key=' . $key);
                if (!empty($f['movie_results'][0])) { $tmdbId = (int)$f['movie_results'][0]['id']; $type = 'movie'; }
                elseif (!empty($f['tv_results'][0])) { $tmdbId = (int)$f['tv_results'][0]['id']; $type = 'tv'; }
            }
            if ($tmdbId > 0) {
                $t = ($type === 'tv') ? 'tv' : 'movie';
                $d = http_json('https://api.themoviedb.org/3/' . $t . '/' . $tmdbId . '?append_to_response=videos&api_key=' . $key);
                $fill = function ($k, $v) use (&$m) { if ($m[$k] === '' && $v !== '') $m[$k] = $v; };
                $date = na($d['release_date'] ?? '') ?: na($d['first_air_date'] ?? '');
                $fill('title', na($d['title'] ?? '') ?: na($d['name'] ?? ''));
                $fill('year', substr($date, 0, 4));
                $fill('rating', ((float)($d['vote_average'] ?? 0)) > 0 ? number_format((float)$d['vote_average'], 1) : '');
                $fill('overview', na($d['overview'] ?? ''));
                $fill('poster', tmdb_img($d['poster_path'] ?? '', 'w500'));
                $fill('backdrop', tmdb_img($d['backdrop_path'] ?? '', 'w1280'));
                $mins = $t === 'movie' ? (int)($d['runtime'] ?? 0) : (int)($d['episode_run_time'][0] ?? 0);
                $fill('runtime', $mins > 0 ? $mins . ' min' : '');
                $names = [];
                foreach (($d['genres'] ?? []) as $g) { if (!empty($g['name'])) $names[] = $g['name']; }
                $fill('genres', implode(', ', $names));
                $fill('imdb', na($d['imdb_id'] ?? ''));
                $best = -1;
                foreach (($d['videos']['results'] ?? []) as $v) {
                    if (($v['site'] ?? '') !== 'YouTube' || empty($v['key'])) continue;
                    $score = ((($v['type'] ?? '') === 'Trailer') ? 4 : ((($v['type'] ?? '') === 'Teaser') ? 2 : 0)) + (!empty($v['official']) ? 1 : 0);
                    if ($score > $best) { $best = $score; $m['trailer'] = 'https://www.youtube.com/watch?v=' . $v['key']; }
                }
                $m['kind'] = $t === 'tv' ? 'series' : $m['kind'];
            }
        } catch (Exception $e) { /* TMDB is only the second source */ }
    }
    return $m;
}

// ───────────────────────── sign in ─────────────────────────
if (isset($_GET['logout'])) {
    $_SESSION = [];
    session_destroy();
    redirect(self_url());
}

$loginError = '';
if (empty($_SESSION['ok'])) {
    if ($_SERVER['REQUEST_METHOD'] === 'POST' && isset($_POST['password'])) {
        if (hash_equals(ADMIN_PASSWORD, (string)$_POST['password'])) {
            session_regenerate_id(true);
            $_SESSION['ok'] = true;
            redirect(self_url());
        }
        sleep(1);
        $loginError = 'Wrong password.';
    }
    render_login($loginError);
    exit;
}

try {
    if (empty($_SESSION['schema'])) { ensure_schema(); $_SESSION['schema'] = true; }
} catch (Exception $e) {
    render_fatal('Could not connect to the database: ' . $e->getMessage());
    exit;
}

$action = $_GET['a'] ?? '';

// ───────────────────────── JSON endpoints (auto-fill) ─────────────────────────
if ($action === 'probe') {
    try { json_out(['ok' => true] + probe_link(clean($_GET['url'] ?? '', 1000))); }
    catch (Exception $e) { json_out(['ok' => false, 'error' => $e->getMessage()]); }
}
if ($action === 'meta_search') {
    try { json_out(['ok' => true, 'results' => meta_search(clean($_GET['q'] ?? '', 200))]); }
    catch (Exception $e) { json_out(['ok' => false, 'error' => $e->getMessage()]); }
}
if ($action === 'meta_details') {
    try {
        $type = (($_GET['type'] ?? '') === 'tv') ? 'tv' : 'movie';
        list($meta, $note) = meta_details(clean($_GET['imdb'] ?? '', 20), (int)($_GET['tmdb'] ?? 0), $type);
        json_out(['ok' => true, 'meta' => $meta, 'note' => $note]);
    } catch (Exception $e) { json_out(['ok' => false, 'error' => $e->getMessage()]); }
}

// ───────────────────────── form actions ─────────────────────────
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    csrf_check();
    $post = $_POST['a'] ?? '';
    try {
        if ($post === 'save_item') {
            $id = (int)($_POST['id'] ?? 0);
            $kind = (($_POST['kind'] ?? '') === 'series') ? 'series' : 'movie';
            $name = clean($_POST['name'] ?? '', 255);
            $video = clean($_POST['video_url'] ?? '', 1000);
            if ($name === '') throw new Exception('Please enter a title.');
            if ($kind === 'movie' && !url_ok($video)) throw new Exception('Enter a valid video URL (starting with http:// or https://).');
            if ($kind === 'series') $video = '';
            $image = clean($_POST['image_url'] ?? '', 1000);
            $backdrop = clean($_POST['backdrop_url'] ?? '', 1000);
            $trailer = clean($_POST['trailer_url'] ?? '', 500);
            $vals = [
                $name, url_ok($image) ? $image : '', $video, clean($_POST['description'] ?? '', 1000),
                clean($_POST['rating'] ?? '', 10), clean($_POST['release_year'] ?? '', 8), url_ok($backdrop) ? $backdrop : '', $kind,
                url_ok($trailer) ? $trailer : '', clean($_POST['runtime'] ?? '', 20), clean($_POST['certificate'] ?? '', 20),
                clean($_POST['genres'] ?? '', 150), clean($_POST['imdb_id'] ?? '', 20), clean($_POST['cast_names'] ?? '', 255),
            ];
            $cols = ['name', 'image_url', 'video_url', 'description', 'rating', 'release_year', 'backdrop_url', 'kind', 'trailer_url', 'runtime', 'certificate', 'genres', 'imdb_id', 'cast_names'];
            if ($id > 0) {
                $set = implode(', ', array_map(function ($c) { return $c . ' = ?'; }, $cols));
                $vals[] = $id;
                db()->prepare("UPDATE media_items SET $set WHERE id = ?")->execute($vals);
                flash('ok', 'Saved “' . $name . '”.');
            } else {
                db()->prepare('INSERT INTO media_items(' . implode(', ', $cols) . ') VALUES(' . implode(', ', array_fill(0, count($cols), '?')) . ')')->execute($vals);
                $newId = (int)db()->lastInsertId();
                flash('ok', 'Added “' . $name . '”.');
                touch_rev();
                if ($kind === 'series') redirect(self_url(['a' => 'episodes', 'id' => $newId]));
            }
            touch_rev();
            redirect(self_url());
        }

        if ($post === 'delete_item') {
            $id = (int)($_POST['id'] ?? 0);
            db()->prepare('DELETE FROM episodes WHERE media_id = ?')->execute([$id]);
            db()->prepare('DELETE FROM media_items WHERE id = ?')->execute([$id]);
            touch_rev();
            flash('ok', 'Deleted.');
            redirect(self_url());
        }

        if ($post === 'save_episode' || $post === 'bulk_episodes' || $post === 'delete_episode') {
            $mid = (int)($_POST['media_id'] ?? 0);
            $back = self_url(['a' => 'episodes', 'id' => $mid]);
            if ($post === 'delete_episode') {
                db()->prepare('DELETE FROM episodes WHERE id = ? AND media_id = ?')->execute([(int)($_POST['id'] ?? 0), $mid]);
                flash('ok', 'Episode deleted.');
            } elseif ($post === 'save_episode') {
                $eid = (int)($_POST['id'] ?? 0);
                $season = max(1, (int)($_POST['season'] ?? 1));
                $num = max(1, (int)($_POST['ep_number'] ?? 1));
                $url = clean($_POST['video_url'] ?? '', 1000);
                if (!url_ok($url)) throw new Exception('Enter a valid episode URL (http:// or https://).');
                $title = clean($_POST['title'] ?? '', 255);
                if ($eid > 0) {
                    db()->prepare('UPDATE episodes SET season = ?, ep_number = ?, title = ?, video_url = ? WHERE id = ? AND media_id = ?')->execute([$season, $num, $title, $url, $eid, $mid]);
                } else {
                    db()->prepare('INSERT INTO episodes(media_id, season, ep_number, title, video_url) VALUES(?, ?, ?, ?, ?)')->execute([$mid, $season, $num, $title, $url]);
                }
                flash('ok', 'Episode saved.');
            } else {
                $season = max(1, (int)($_POST['season'] ?? 1));
                $num = max(1, (int)($_POST['start'] ?? 1));
                $added = 0;
                $st = db()->prepare('INSERT INTO episodes(media_id, season, ep_number, title, video_url) VALUES(?, ?, ?, ?, ?)');
                foreach (preg_split('/\r\n|\r|\n/', (string)($_POST['lines'] ?? '')) as $line) {
                    $line = trim($line);
                    if ($line === '') continue;
                    $title = '';
                    $url = $line;
                    if (strpos($line, '|') !== false) { list($title, $url) = array_map('trim', explode('|', $line, 2)); }
                    if (!url_ok($url)) continue;
                    $st->execute([$mid, $season, $num++, clean($title, 255), clean($url, 1000)]);
                    $added++;
                }
                if ($added === 0) throw new Exception('No valid lines found. Use “Title | https://…” or just a URL on each line.');
                flash('ok', $added . ' episode' . ($added === 1 ? '' : 's') . ' added.');
            }
            touch_rev();
            redirect($back);
        }
    } catch (Exception $e) {
        flash('err', $e->getMessage());
        redirect($_SERVER['HTTP_REFERER'] ?? self_url());
    }
}

// ───────────────────────── pages ─────────────────────────
if ($action === 'episodes') {
    $id = (int)($_GET['id'] ?? 0);
    $st = db()->prepare('SELECT * FROM media_items WHERE id = ?');
    $st->execute([$id]);
    $series = $st->fetch();
    if (!$series) { flash('err', 'That title no longer exists.'); redirect(self_url()); }
    $st = db()->prepare('SELECT * FROM episodes WHERE media_id = ? ORDER BY season, ep_number, id');
    $st->execute([$id]);
    render_episodes($series, $st->fetchAll());
    exit;
}

$q = clean($_GET['q'] ?? '', 100);
$filter = in_array(($_GET['k'] ?? ''), ['movie', 'series'], true) ? $_GET['k'] : '';
$sql = 'SELECT m.*, (SELECT COUNT(*) FROM episodes e WHERE e.media_id = m.id) AS ep_count FROM media_items m WHERE 1=1';
$args = [];
if ($q !== '') { $sql .= ' AND m.name LIKE ?'; $args[] = '%' . $q . '%'; }
if ($filter !== '') { $sql .= ' AND m.kind = ?'; $args[] = $filter; }
$sql .= ' ORDER BY m.id DESC';
$st = db()->prepare($sql);
$st->execute($args);
$items = $st->fetchAll();
$stats = db()->query("SELECT SUM(kind <> 'series') AS movies, SUM(kind = 'series') AS series, (SELECT COUNT(*) FROM episodes) AS episodes FROM media_items")->fetch();
render_library($items, $stats, $q, $filter);
exit;

// ═════════════════════════ views ═════════════════════════

function icon($name) { return '<svg class="i" aria-hidden="true"><use href="#i-' . $name . '"/></svg>'; }

function page_head($title) {
    $favicon = 'data:image/png;base64,' . LOGO_B64;
    ?>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex, nofollow">
<title><?= h($title) ?> · <?= h(APP_NAME) ?></title>
<link rel="icon" type="image/png" href="<?= $favicon ?>">
<style><?php echo admin_css(); ?></style>
</head>
<body>
<?php echo icon_sprite(); ?>
<?php
}

function render_fatal($msg) {
    page_head('Error');
    echo '<div class="login"><div class="login-card"><h1>Something went wrong</h1><p class="muted">' . h($msg) . '</p></div></div></body></html>';
}

function render_login($error) {
    page_head('Sign in');
    ?>
<div class="login">
  <form class="login-card" method="post" autocomplete="off">
    <img class="logo-big" src="data:image/png;base64,<?= LOGO_B64 ?>" alt="">
    <h1><?= h(APP_NAME) ?></h1>
    <p class="muted">Manage movies, videos and web series for your Smart TV app.</p>
    <?php if ($error): ?><div class="alert err"><?= h($error) ?></div><?php endif; ?>
    <?php if (ADMIN_PASSWORD === 'ChangeMe!2026'): ?><div class="alert warn">Security: change ADMIN_PASSWORD at the top of admin.php.</div><?php endif; ?>
    <label>Password</label>
    <input type="password" name="password" autofocus required>
    <button class="btn primary block" type="submit">Sign in</button>
  </form>
</div>
</body></html>
<?php
}

function layout_open($title, $active, $q = '') {
    page_head($title);
    $flash = $_SESSION['flash'] ?? null;
    unset($_SESSION['flash']);
    ?>
<div class="app">
  <aside class="side">
    <div class="brand"><img src="data:image/png;base64,<?= LOGO_B64 ?>" alt=""><div><b>Smart TV</b><span>Admin</span></div></div>
    <nav>
      <a class="<?= $active === 'all' ? 'on' : '' ?>" href="<?= h(self_url()) ?>"><?= icon('grid') ?>Library</a>
      <a class="<?= $active === 'movie' ? 'on' : '' ?>" href="<?= h(self_url(['k' => 'movie'])) ?>"><?= icon('film') ?>Movies &amp; Videos</a>
      <a class="<?= $active === 'series' ? 'on' : '' ?>" href="<?= h(self_url(['k' => 'series'])) ?>"><?= icon('layers') ?>Web Series</a>
    </nav>
    <div class="side-foot">
      <a href="?logout=1"><?= icon('logout') ?>Sign out</a>
    </div>
  </aside>
  <main class="main">
    <header class="top">
      <form class="search" method="get">
        <?= icon('search') ?>
        <input type="search" name="q" value="<?= h($q) ?>" placeholder="Search titles…">
        <?php if (isset($_GET['k'])): ?><input type="hidden" name="k" value="<?= h($_GET['k']) ?>"><?php endif; ?>
      </form>
      <div class="top-actions">
        <?php if ($active !== 'episodes'): ?><button class="btn primary" type="button" onclick="openItem(null)"><?= icon('plus') ?>Add title</button><?php endif; ?>
      </div>
    </header>
    <?php if ($flash): ?><div class="alert <?= $flash[0] === 'ok' ? 'ok' : 'err' ?>"><?= h($flash[1]) ?></div><?php endif; ?>
<?php
}

function layout_close() {
    ?>
  </main>
</div>
<div class="toast" id="toast"></div>
<script><?php echo admin_js(); ?></script>
</body>
</html>
<?php
}

function item_form_modal() {
    ?>
<div class="modal" id="itemModal" aria-hidden="true">
  <div class="sheet wide">
    <div class="sheet-head"><h2 id="itemTitle">Add title</h2><button class="icon-btn" type="button" onclick="closeModals()"><?= icon('x') ?></button></div>
    <form method="post" id="itemForm" class="sheet-body">
      <input type="hidden" name="csrf" value="<?= h(csrf()) ?>">
      <input type="hidden" name="a" value="save_item">
      <input type="hidden" name="id" id="f_id" value="0">
      <input type="hidden" name="imdb_id" id="f_imdb">
      <input type="hidden" name="cast_names" id="f_cast">
      <input type="hidden" name="backdrop_url" id="f_backdrop">

      <div class="seg">
        <label><input type="radio" name="kind" value="movie" checked> <?= icon('film') ?>Movie / Video</label>
        <label><input type="radio" name="kind" value="series"> <?= icon('layers') ?>Web Series</label>
      </div>

      <div class="autofill">
        <div class="af-row">
          <input type="text" id="afQuery" placeholder="Auto-fill from IMDb: type a title or paste an imdb.com/title/tt… link">
          <button class="btn" type="button" id="afBtn"><?= icon('wand') ?>Find</button>
        </div>
        <div id="afMsg" class="muted small"></div>
        <div id="afResults" class="af-results"></div>
      </div>

      <div class="form-grid">
        <div class="col-span-2"><label>Title</label><input type="text" name="name" id="f_name" required maxlength="255"></div>
        <div class="col-span-2" id="videoRow"><label>Video URL <span class="muted small">(direct file / .m3u8, YouTube, Facebook, or any web page that has the video)</span></label><div class="af-row"><input type="text" name="video_url" id="f_video" placeholder="https://…"><button class="btn" type="button" id="probeBtn">Check link</button></div><div id="probeMsg" class="muted small" style="margin-top:6px"></div></div>
        <div class="col-span-2 series-note" id="seriesNote" hidden><?= icon('layers') ?>Save first, then add seasons and episodes on the next screen.</div>
        <div class="col-span-2"><label>Poster image URL</label><input type="text" name="image_url" id="f_image" placeholder="https://…"></div>
        <div class="col-span-2"><label>Trailer URL <span class="muted small">(YouTube)</span></label><input type="text" name="trailer_url" id="f_trailer" placeholder="https://www.youtube.com/watch?v=…"></div>
        <div class="col-span-2"><label>Description</label><textarea name="description" id="f_desc" rows="3" maxlength="1000"></textarea></div>
        <div><label>IMDb rating</label><input type="text" name="rating" id="f_rating" maxlength="10" placeholder="7.8"></div>
        <div><label>Release year</label><input type="text" name="release_year" id="f_year" maxlength="8" placeholder="2024"></div>
        <div><label>Length</label><input type="text" name="runtime" id="f_runtime" maxlength="20" placeholder="148 min"></div>
        <div><label>Certificate</label><input type="text" name="certificate" id="f_cert" maxlength="20" placeholder="PG-13"></div>
        <div class="col-span-2"><label>Genres</label><input type="text" name="genres" id="f_genres" maxlength="150" placeholder="Action, Sci-Fi"></div>
      </div>
      <div class="poster-prev"><img id="posterPrev" alt="" hidden><span class="muted small" id="posterHint">Poster preview</span></div>

      <div class="sheet-foot">
        <button class="btn ghost" type="button" onclick="closeModals()">Cancel</button>
        <button class="btn primary" type="submit"><?= icon('check') ?>Save</button>
      </div>
    </form>
  </div>
</div>
<form method="post" id="delForm" hidden>
  <input type="hidden" name="csrf" value="<?= h(csrf()) ?>"><input type="hidden" name="a" value="delete_item"><input type="hidden" name="id" id="del_id">
</form>
<?php
}

function render_library($items, $stats, $q, $filter) {
    $active = $filter === 'movie' ? 'movie' : ($filter === 'series' ? 'series' : 'all');
    layout_open('Library', $active, $q);
    $map = [];
    foreach ($items as $it) $map[$it['id']] = $it;
    ?>
    <section class="stats">
      <div class="stat"><span class="stat-ic a"><?= icon('film') ?></span><div><b><?= (int)$stats['movies'] ?></b><span>Movies &amp; videos</span></div></div>
      <div class="stat"><span class="stat-ic b"><?= icon('layers') ?></span><div><b><?= (int)$stats['series'] ?></b><span>Web series</span></div></div>
      <div class="stat"><span class="stat-ic c"><?= icon('list') ?></span><div><b><?= (int)$stats['episodes'] ?></b><span>Episodes</span></div></div>
    </section>

    <div class="section-head">
      <h2><?= $filter === 'movie' ? 'Movies &amp; Videos' : ($filter === 'series' ? 'Web Series' : 'All titles') ?> <span class="count"><?= count($items) ?></span></h2>
      <div class="chips">
        <a class="chip <?= $filter === '' ? 'on' : '' ?>" href="<?= h(self_url($q !== '' ? ['q' => $q] : [])) ?>">All</a>
        <a class="chip <?= $filter === 'movie' ? 'on' : '' ?>" href="<?= h(self_url(['k' => 'movie'] + ($q !== '' ? ['q' => $q] : []))) ?>">Movies</a>
        <a class="chip <?= $filter === 'series' ? 'on' : '' ?>" href="<?= h(self_url(['k' => 'series'] + ($q !== '' ? ['q' => $q] : []))) ?>">Series</a>
      </div>
    </div>

    <?php if (!$items): ?>
      <div class="empty"><?= icon('film') ?><h3>Nothing here yet</h3><p class="muted">Click <b>Add title</b> to add your first movie, video or web series.</p></div>
    <?php else: ?>
    <div class="grid">
      <?php foreach ($items as $it): $isSeries = $it['kind'] === 'series'; ?>
      <article class="card">
        <div class="poster">
          <?php if ($it['image_url'] !== ''): ?><img loading="lazy" src="<?= h($it['image_url']) ?>" alt="" onerror="this.remove()"><?php endif; ?>
          <div class="poster-fallback"><?= icon($isSeries ? 'layers' : 'film') ?></div>
          <span class="badge <?= $isSeries ? 'series' : '' ?>"><?= $isSeries ? 'SERIES' : 'MOVIE' ?></span>
          <?php if ($it['rating'] !== ''): ?><span class="rate"><?= icon('star') ?><?= h($it['rating']) ?></span><?php endif; ?>
        </div>
        <div class="card-body">
          <h3 title="<?= h($it['name']) ?>"><?= h($it['name']) ?></h3>
          <p class="muted small"><?= h(implode(' · ', array_filter([$it['release_year'], $it['runtime'], $it['certificate']]))) ?: '&nbsp;' ?></p>
          <?php if ($isSeries): ?><p class="small ep"><?= (int)$it['ep_count'] ?> episode<?= (int)$it['ep_count'] === 1 ? '' : 's' ?></p><?php endif; ?>
        </div>
        <div class="card-actions">
          <?php if ($isSeries): ?>
            <a class="btn small primary" href="<?= h(self_url(['a' => 'episodes', 'id' => $it['id']])) ?>"><?= icon('list') ?>Episodes</a>
          <?php else: ?>
            <a class="btn small" href="<?= h($it['video_url']) ?>" target="_blank" rel="noopener noreferrer"><?= icon('play') ?>Test</a>
          <?php endif; ?>
          <button class="icon-btn" type="button" title="Edit" onclick="openItem(<?= (int)$it['id'] ?>)"><?= icon('edit') ?></button>
          <button class="icon-btn danger" type="button" title="Delete" onclick="deleteItem(<?= (int)$it['id'] ?>)"><?= icon('trash') ?></button>
        </div>
      </article>
      <?php endforeach; ?>
    </div>
    <?php endif; ?>
    <?php item_form_modal(); ?>
    <script>window.ITEMS = <?= json_encode($map, JSON_HEX_TAG | JSON_HEX_AMP | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_UNESCAPED_UNICODE) ?>; window.NAMES = {};</script>
<?php
    layout_close();
}

function render_episodes($series, $episodes) {
    layout_open($series['name'] . ' · Episodes', 'episodes');
    $bySeason = [];
    $maxNum = [];
    foreach ($episodes as $e) {
        $bySeason[$e['season']][] = $e;
        $maxNum[$e['season']] = max($maxNum[$e['season']] ?? 0, (int)$e['ep_number']);
    }
    ksort($bySeason);
    $lastSeason = $bySeason ? max(array_keys($bySeason)) : 1;
    $nextNum = ($maxNum[$lastSeason] ?? 0) + 1;
    $mid = (int)$series['id'];
    ?>
    <a class="back" href="<?= h(self_url(['k' => 'series'])) ?>"><?= icon('chevron-left') ?>All web series</a>
    <section class="series-head">
      <div class="poster small-p"><?php if ($series['image_url'] !== ''): ?><img src="<?= h($series['image_url']) ?>" alt="" onerror="this.remove()"><?php endif; ?><div class="poster-fallback"><?= icon('layers') ?></div></div>
      <div class="series-info">
        <span class="badge series static">WEB SERIES</span>
        <h1><?= h($series['name']) ?></h1>
        <p class="muted"><?= h(implode(' · ', array_filter([$series['release_year'], $series['rating'] !== '' ? '★ ' . $series['rating'] : '', $series['genres']]))) ?></p>
        <p class="muted small"><?= count($episodes) ?> episode<?= count($episodes) === 1 ? '' : 's' ?> in <?= count($bySeason) ?> season<?= count($bySeason) === 1 ? '' : 's' ?></p>
      </div>
      <div class="series-actions">
        <button class="btn" type="button" onclick="openBulk()"><?= icon('list') ?>Bulk add</button>
        <button class="btn primary" type="button" onclick="openEpisode(null)"><?= icon('plus') ?>Add episode</button>
      </div>
    </section>

    <?php if (!$episodes): ?>
      <div class="empty"><?= icon('layers') ?><h3>No episodes yet</h3><p class="muted">Add them one by one, or paste many links at once with <b>Bulk add</b>.</p></div>
    <?php endif; ?>

    <?php foreach ($bySeason as $season => $list): ?>
      <section class="season">
        <h3>Season <?= (int)$season ?> <span class="count"><?= count($list) ?></span></h3>
        <div class="table">
          <?php foreach ($list as $e): ?>
          <div class="row">
            <span class="num">E<?= (int)$e['ep_number'] ?></span>
            <div class="grow"><b><?= h($e['title'] !== '' ? $e['title'] : 'Episode ' . $e['ep_number']) ?></b><div class="muted small url"><?= h($e['video_url']) ?></div></div>
            <a class="icon-btn" title="Test play" href="<?= h($e['video_url']) ?>" target="_blank" rel="noopener noreferrer"><?= icon('play') ?></a>
            <button class="icon-btn" type="button" title="Edit" onclick="openEpisode(<?= (int)$e['id'] ?>)"><?= icon('edit') ?></button>
            <button class="icon-btn danger" type="button" title="Delete" onclick="deleteEpisode(<?= (int)$e['id'] ?>)"><?= icon('trash') ?></button>
          </div>
          <?php endforeach; ?>
        </div>
      </section>
    <?php endforeach; ?>

    <div class="modal" id="epModal" aria-hidden="true">
      <div class="sheet">
        <div class="sheet-head"><h2 id="epTitle">Add episode</h2><button class="icon-btn" type="button" onclick="closeModals()"><?= icon('x') ?></button></div>
        <form method="post" class="sheet-body">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>"><input type="hidden" name="a" value="save_episode">
          <input type="hidden" name="media_id" value="<?= $mid ?>"><input type="hidden" name="id" id="e_id" value="0">
          <div class="form-grid">
            <div><label>Season</label><input type="number" min="1" name="season" id="e_season" value="<?= (int)$lastSeason ?>"></div>
            <div><label>Episode / part</label><input type="number" min="1" name="ep_number" id="e_num" value="<?= (int)$nextNum ?>"></div>
            <div class="col-span-2"><label>Title <span class="muted small">(optional)</span></label><input type="text" name="title" id="e_title" maxlength="255"></div>
            <div class="col-span-2"><label>Video URL</label><input type="text" name="video_url" id="e_url" placeholder="https://…" required></div>
          </div>
          <div class="sheet-foot"><button class="btn ghost" type="button" onclick="closeModals()">Cancel</button><button class="btn primary" type="submit"><?= icon('check') ?>Save</button></div>
        </form>
      </div>
    </div>

    <div class="modal" id="bulkModal" aria-hidden="true">
      <div class="sheet">
        <div class="sheet-head"><h2>Bulk add episodes</h2><button class="icon-btn" type="button" onclick="closeModals()"><?= icon('x') ?></button></div>
        <form method="post" class="sheet-body">
          <input type="hidden" name="csrf" value="<?= h(csrf()) ?>"><input type="hidden" name="a" value="bulk_episodes"><input type="hidden" name="media_id" value="<?= $mid ?>">
          <div class="form-grid">
            <div><label>Season</label><input type="number" min="1" name="season" value="<?= (int)$lastSeason ?>"></div>
            <div><label>First episode number</label><input type="number" min="1" name="start" value="<?= (int)$nextNum ?>"></div>
            <div class="col-span-2"><label>One episode per line</label>
              <textarea name="lines" rows="8" placeholder="Part 1 | https://example.com/ep1.m3u8&#10;Part 2 | https://example.com/ep2.m3u8&#10;https://example.com/ep3.mp4"></textarea>
              <p class="muted small">Format: <code>Title | URL</code> or just the URL. Numbers continue automatically.</p></div>
          </div>
          <div class="sheet-foot"><button class="btn ghost" type="button" onclick="closeModals()">Cancel</button><button class="btn primary" type="submit"><?= icon('plus') ?>Add all</button></div>
        </form>
      </div>
    </div>

    <form method="post" id="delEp" hidden><input type="hidden" name="csrf" value="<?= h(csrf()) ?>"><input type="hidden" name="a" value="delete_episode"><input type="hidden" name="media_id" value="<?= $mid ?>"><input type="hidden" name="id" id="delEp_id"></form>
    <script>window.EPS = <?= json_encode(array_column($episodes, null, 'id'), JSON_HEX_TAG | JSON_HEX_AMP | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_UNESCAPED_UNICODE) ?>;</script>
<?php
    layout_close();
}

function icon_sprite() {
    $p = [
        'plus' => '<path d="M12 5v14M5 12h14"/>',
        'search' => '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
        'edit' => '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z"/>',
        'trash' => '<path d="M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6M10 11v6M14 11v6"/>',
        'film' => '<rect x="3" y="3" width="18" height="18" rx="2"/><path d="M7 3v18M17 3v18M3 8h4M3 12h4M3 16h4M17 8h4M17 12h4M17 16h4"/>',
        'layers' => '<path d="m12 2 10 5-10 5L2 7Z"/><path d="m2 12 10 5 10-5M2 17l10 5 10-5"/>',
        'list' => '<path d="M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01"/>',
        'play' => '<path d="M6 4l14 8-14 8Z"/>',
        'star' => '<path d="m12 2 3.1 6.3 6.9 1-5 4.9 1.2 6.8L12 17.8 5.8 21l1.2-6.8-5-4.9 6.9-1Z"/>',
        'logout' => '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"/>',
        'wand' => '<path d="M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9ZM19 3v4M21 5h-4"/>',
        'x' => '<path d="M18 6 6 18M6 6l12 12"/>',
        'grid' => '<rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/>',
        'check' => '<path d="M20 6 9 17l-5-5"/>',
        'chevron-left' => '<path d="m15 18-6-6 6-6"/>',
    ];
    $s = '<svg width="0" height="0" style="position:absolute" aria-hidden="true"><defs>';
    foreach ($p as $id => $d) $s .= '<symbol id="i-' . $id . '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' . $d . '</symbol>';
    return $s . '</defs></svg>';
}

function admin_css() {
    return <<<'CSS'
:root{--bg:#0a1022;--bg2:#0e1730;--panel:#121d3b;--panel2:#18254a;--line:rgba(255,255,255,.09);--text:#eef2ff;--muted:#93a3cc;--accent:#2d7bff;--accent2:#7c4dff;--ok:#26c281;--err:#ff5c6c;--warn:#ffb300}
*{box-sizing:border-box}html,body{margin:0;height:100%}
body{font-family:Inter,"Segoe UI",system-ui,-apple-system,Roboto,Helvetica,Arial,sans-serif;background:radial-gradient(1200px 600px at 80% -10%,#16307a55,transparent),var(--bg);color:var(--text);font-size:15px;line-height:1.45}
a{color:inherit;text-decoration:none}.muted{color:var(--muted)}.small{font-size:12.5px}code{background:var(--panel2);padding:1px 6px;border-radius:6px}
.i{width:18px;height:18px;flex:none;vertical-align:-3px}
.app{display:flex;min-height:100vh}
.side{width:244px;background:linear-gradient(180deg,#0b1430,#0a1124);border-right:1px solid var(--line);padding:20px 14px;display:flex;flex-direction:column;position:sticky;top:0;height:100vh}
.brand{display:flex;align-items:center;gap:12px;padding:4px 8px 22px}.brand img{width:44px;height:44px}.brand b{display:block;font-size:18px;letter-spacing:.2px}.brand span{color:var(--muted);font-size:12px;letter-spacing:1.5px;text-transform:uppercase}
.side nav{display:flex;flex-direction:column;gap:4px}
.side nav a,.side-foot a{display:flex;align-items:center;gap:12px;padding:11px 14px;border-radius:12px;color:var(--muted);font-weight:500}
.side nav a:hover,.side-foot a:hover{background:rgba(255,255,255,.06);color:var(--text)}
.side nav a.on{background:linear-gradient(90deg,rgba(45,123,255,.28),rgba(124,77,255,.16));color:#fff;box-shadow:inset 3px 0 0 var(--accent)}
.side-foot{margin-top:auto}
.main{flex:1;padding:22px 34px 60px;min-width:0}
.top{display:flex;align-items:center;gap:16px;margin-bottom:22px}
.search{flex:1;max-width:520px;display:flex;align-items:center;gap:10px;background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:0 14px;color:var(--muted)}
.search input{flex:1;background:none;border:0;color:var(--text);padding:12px 0;font-size:15px;outline:0}
.top-actions{margin-left:auto}
.btn{display:inline-flex;align-items:center;gap:8px;border:1px solid var(--line);background:var(--panel2);color:var(--text);padding:10px 16px;border-radius:12px;font-size:14px;font-weight:600;cursor:pointer;transition:.15s}
.btn:hover{background:#21325f}.btn.primary{background:linear-gradient(135deg,var(--accent),var(--accent2));border-color:transparent}.btn.primary:hover{filter:brightness(1.1)}
.btn.ghost{background:transparent}.btn.small{padding:7px 12px;font-size:13px;border-radius:10px}.btn.block{width:100%;justify-content:center;margin-top:14px;padding:13px}
.icon-btn{display:inline-grid;place-items:center;width:36px;height:36px;border-radius:10px;border:1px solid var(--line);background:transparent;color:var(--muted);cursor:pointer}
.icon-btn:hover{background:rgba(255,255,255,.08);color:#fff}.icon-btn.danger:hover{background:rgba(255,92,108,.18);color:var(--err);border-color:rgba(255,92,108,.4)}
.alert{padding:12px 16px;border-radius:12px;margin:0 0 18px;font-weight:500}.alert.ok{background:rgba(38,194,129,.14);border:1px solid rgba(38,194,129,.4);color:#8ef0c4}.alert.err{background:rgba(255,92,108,.14);border:1px solid rgba(255,92,108,.4);color:#ffb0b8}.alert.warn{background:rgba(255,179,0,.12);border:1px solid rgba(255,179,0,.4);color:#ffd36b}
.stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:14px;margin-bottom:26px}
.stat{display:flex;align-items:center;gap:14px;background:var(--panel);border:1px solid var(--line);border-radius:16px;padding:16px 18px}
.stat b{font-size:26px;display:block;line-height:1.1}.stat span{color:var(--muted);font-size:13px}
.stat-ic{width:46px;height:46px;border-radius:14px;display:grid;place-items:center;color:#fff}.stat-ic .i{width:22px;height:22px}.stat-ic.a{background:linear-gradient(135deg,#2d7bff,#00b8d9)}.stat-ic.b{background:linear-gradient(135deg,#7c4dff,#ff4081)}.stat-ic.c{background:linear-gradient(135deg,#26c281,#00b8d9)}
.section-head{display:flex;align-items:center;gap:16px;margin-bottom:16px;flex-wrap:wrap}.section-head h2{margin:0;font-size:20px}
.count{background:rgba(255,255,255,.1);color:var(--muted);font-size:12px;padding:2px 9px;border-radius:99px;margin-left:8px;font-weight:600}
.chips{margin-left:auto;display:flex;gap:8px}.chip{padding:7px 14px;border-radius:99px;border:1px solid var(--line);color:var(--muted);font-weight:600;font-size:13px}.chip.on,.chip:hover{background:rgba(45,123,255,.2);color:#fff;border-color:rgba(45,123,255,.5)}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(190px,1fr));gap:20px}
.card{background:var(--panel);border:1px solid var(--line);border-radius:16px;overflow:hidden;display:flex;flex-direction:column;transition:.18s}
.card:hover{transform:translateY(-3px);border-color:rgba(45,123,255,.5);box-shadow:0 14px 34px rgba(0,0,0,.35)}
.poster{position:relative;aspect-ratio:2/3;background:linear-gradient(160deg,#123b8c,#0b6bc9);overflow:hidden}
.poster img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;z-index:1}.poster-fallback{position:absolute;inset:0;display:grid;place-items:center;color:rgba(255,255,255,.45)}.poster-fallback .i{width:44px;height:44px}
.badge{position:absolute;top:10px;left:10px;z-index:2;background:rgba(0,0,0,.6);font-size:11px;font-weight:700;padding:3px 8px;border-radius:7px;letter-spacing:.6px}.badge.series{background:var(--accent2)}.badge.static{position:static;display:inline-block}
.rate{position:absolute;top:10px;right:10px;z-index:2;background:rgba(0,0,0,.65);color:#ffd36b;font-size:12px;font-weight:700;padding:3px 8px;border-radius:7px;display:flex;gap:4px;align-items:center}.rate .i{width:13px;height:13px;fill:currentColor}
.card-body{padding:12px 14px 4px;flex:1}.card-body h3{margin:0 0 3px;font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.card-body p{margin:0}.ep{color:#b9a4ff;font-weight:600;margin-top:4px!important}
.card-actions{display:flex;gap:8px;padding:10px 14px 14px;align-items:center}.card-actions .btn{margin-right:auto}
.empty{text-align:center;padding:70px 20px;background:var(--panel);border:1px dashed var(--line);border-radius:18px;color:var(--muted)}.empty .i{width:46px;height:46px;opacity:.6}.empty h3{color:var(--text);margin:10px 0 4px}
.back{display:inline-flex;align-items:center;gap:6px;color:var(--muted);margin-bottom:14px;font-weight:600}.back:hover{color:#fff}
.series-head{display:flex;gap:22px;align-items:flex-end;background:var(--panel);border:1px solid var(--line);border-radius:18px;padding:20px;margin-bottom:24px;flex-wrap:wrap}
.small-p{width:110px;aspect-ratio:2/3;border-radius:12px;flex:none}.series-info{flex:1;min-width:220px}.series-info h1{margin:8px 0 4px;font-size:28px}.series-info p{margin:2px 0}.series-actions{display:flex;gap:10px}
.season h3{font-size:18px;margin:26px 0 12px}.table{background:var(--panel);border:1px solid var(--line);border-radius:16px;overflow:hidden}
.row{display:flex;align-items:center;gap:14px;padding:12px 16px;border-bottom:1px solid var(--line)}.row:last-child{border-bottom:0}.row:hover{background:rgba(255,255,255,.04)}
.num{background:linear-gradient(135deg,var(--accent),var(--accent2));font-weight:800;border-radius:10px;padding:6px 10px;min-width:48px;text-align:center;font-size:13px}.grow{flex:1;min-width:0}.url{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.modal{position:fixed;inset:0;background:rgba(3,7,20,.72);backdrop-filter:blur(4px);display:none;align-items:flex-start;justify-content:center;padding:4vh 16px;overflow:auto;z-index:50}.modal.open{display:flex}
.sheet{width:min(560px,100%);background:var(--bg2);border:1px solid var(--line);border-radius:20px;box-shadow:0 30px 80px rgba(0,0,0,.55)}.sheet.wide{width:min(760px,100%)}
.sheet-head{display:flex;align-items:center;justify-content:space-between;padding:18px 22px;border-bottom:1px solid var(--line)}.sheet-head h2{margin:0;font-size:19px}.sheet-body{padding:20px 22px 22px}
.sheet-foot{display:flex;justify-content:flex-end;gap:10px;margin-top:20px}
label{display:block;font-size:12.5px;font-weight:700;color:#b7c4e8;margin:0 0 6px;letter-spacing:.3px;text-transform:uppercase}label .small{text-transform:none;font-weight:500;letter-spacing:0}
input[type=text],input[type=number],input[type=password],textarea{width:100%;background:var(--panel);border:1px solid var(--line);border-radius:11px;color:var(--text);padding:11px 13px;font:inherit;outline:0}
input:focus,textarea:focus{border-color:var(--accent);box-shadow:0 0 0 3px rgba(45,123,255,.25)}textarea{resize:vertical}
.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:14px}.col-span-2{grid-column:span 2}
.seg{display:flex;gap:10px;margin-bottom:16px}.seg label{flex:1;margin:0;text-transform:none;font-size:14px;font-weight:600;display:flex;gap:8px;align-items:center;justify-content:center;padding:11px;border:1px solid var(--line);border-radius:12px;background:var(--panel);cursor:pointer;color:var(--text)}
.seg input{display:none}.seg label:has(input:checked){background:linear-gradient(135deg,rgba(45,123,255,.35),rgba(124,77,255,.3));border-color:var(--accent)}
.autofill{background:linear-gradient(135deg,rgba(45,123,255,.12),rgba(124,77,255,.1));border:1px solid rgba(45,123,255,.35);border-radius:14px;padding:12px;margin-bottom:18px}
.af-row{display:flex;gap:10px}.af-row input{flex:1}#afMsg{margin-top:8px;min-height:0}
.af-results{display:grid;gap:8px;margin-top:8px}.af-item{display:flex;gap:12px;align-items:center;padding:8px;border-radius:12px;background:var(--panel);border:1px solid var(--line);cursor:pointer;text-align:left;color:var(--text);font:inherit;width:100%}.af-item:hover{border-color:var(--accent)}
.af-item img{width:38px;height:56px;object-fit:cover;border-radius:6px;background:var(--panel2)}.af-item b{display:block}
.series-note{display:flex;gap:10px;align-items:center;background:rgba(124,77,255,.15);border:1px solid rgba(124,77,255,.4);padding:12px 14px;border-radius:12px;color:#d2c4ff}
.poster-prev{display:flex;align-items:center;gap:14px;margin-top:14px}.poster-prev img{width:70px;aspect-ratio:2/3;object-fit:cover;border-radius:8px}
.toast{position:fixed;bottom:24px;left:50%;transform:translateX(-50%) translateY(30px);background:#1b2a55;border:1px solid var(--line);padding:12px 18px;border-radius:12px;opacity:0;pointer-events:none;transition:.25s;z-index:80}.toast.show{opacity:1;transform:translateX(-50%)}
.login{min-height:100vh;display:grid;place-items:center;padding:20px;background:radial-gradient(900px 500px at 50% -10%,#1a3a8a66,transparent),var(--bg)}
.login-card{width:min(400px,100%);background:var(--bg2);border:1px solid var(--line);border-radius:22px;padding:30px;box-shadow:0 30px 80px rgba(0,0,0,.5)}.login-card h1{margin:12px 0 4px;font-size:24px}.logo-big{width:72px;height:72px}.login-card label{margin-top:18px}
@media(max-width:860px){.side{display:none}.main{padding:16px}.form-grid{grid-template-columns:1fr}.col-span-2{grid-column:auto}}
CSS;
}

function admin_js() {
    return <<<'JS'
const $ = (s, r) => (r || document).querySelector(s);
const toast = (m) => { const t = $('#toast'); t.textContent = m; t.classList.add('show'); setTimeout(() => t.classList.remove('show'), 2600); };
function openModal(id) { const m = $(id); m.classList.add('open'); m.setAttribute('aria-hidden', 'false'); }
function closeModals() { document.querySelectorAll('.modal').forEach(m => { m.classList.remove('open'); m.setAttribute('aria-hidden', 'true'); }); }
document.addEventListener('keydown', e => { if (e.key === 'Escape') closeModals(); });
document.addEventListener('mousedown', e => { if (e.target.classList && e.target.classList.contains('modal')) closeModals(); });

/* ---------- titles ---------- */
const F = { id:'#f_id', name:'#f_name', video:'#f_video', image:'#f_image', backdrop:'#f_backdrop', trailer:'#f_trailer', desc:'#f_desc',
  rating:'#f_rating', year:'#f_year', runtime:'#f_runtime', cert:'#f_cert', genres:'#f_genres', imdb:'#f_imdb', cast:'#f_cast' };
function setKind(k) { document.querySelectorAll('input[name=kind]').forEach(r => r.checked = (r.value === k)); syncKind(); }
function syncKind() {
  const series = ($('input[name=kind]:checked') || {}).value === 'series';
  $('#videoRow').hidden = series; $('#seriesNote').hidden = !series;
}
function syncPoster() {
  const u = $(F.image).value.trim(), img = $('#posterPrev');
  if (/^https?:\/\//i.test(u)) { img.src = u; img.hidden = false; $('#posterHint').textContent = 'Poster preview'; }
  else { img.hidden = true; $('#posterHint').textContent = 'Poster preview appears here'; }
}
function openItem(id) {
  const it = id ? window.ITEMS[id] : null;
  $('#itemTitle').textContent = it ? 'Edit title' : 'Add title';
  $(F.id).value = it ? it.id : 0;
  $(F.name).value = it ? it.name : ''; $(F.video).value = it ? it.video_url : ''; $(F.image).value = it ? it.image_url : '';
  $(F.backdrop).value = it ? it.backdrop_url : ''; $(F.trailer).value = it ? it.trailer_url : ''; $(F.desc).value = it ? it.description : '';
  $(F.rating).value = it ? it.rating : ''; $(F.year).value = it ? it.release_year : ''; $(F.runtime).value = it ? it.runtime : '';
  $(F.cert).value = it ? it.certificate : ''; $(F.genres).value = it ? it.genres : ''; $(F.imdb).value = it ? it.imdb_id : ''; $(F.cast).value = it ? it.cast_names : '';
  setKind(it && it.kind === 'series' ? 'series' : 'movie');
  $('#afQuery').value = it ? it.name : ''; $('#afResults').innerHTML = ''; $('#afMsg').textContent = '';
  $('#probeMsg').textContent = ''; syncPoster(); openModal('#itemModal'); setTimeout(() => $(F.name).focus(), 50);
}
function deleteItem(id) {
  const it = window.ITEMS[id];
  if (confirm('Delete “' + (it ? it.name : 'this title') + '”' + (it && it.kind === 'series' ? ' and all its episodes' : '') + '? This cannot be undone.')) { $('#del_id').value = id; $('#delForm').submit(); }
}
if ($('#itemModal')) {
  document.querySelectorAll('input[name=kind]').forEach(r => r.addEventListener('change', syncKind));
  $(F.image).addEventListener('input', syncPoster);
  $('#probeBtn').addEventListener('click', async () => {
    const u = $(F.video).value.trim(); const box = $('#probeMsg');
    if (!u) { box.textContent = 'Paste a link first.'; return; }
    box.textContent = 'Checking…';
    try {
      const r = await (await fetch('?a=probe&url=' + encodeURIComponent(u), { credentials: 'same-origin' })).json();
      box.textContent = r.ok ? '✓ ' + r.msg : '✗ ' + r.error;
    } catch (e) { box.textContent = 'Check failed: ' + e.message; }
  });

  /* auto-fill from IMDb (OMDb) / TMDB */
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  async function getJson(url) { const r = await fetch(url, { credentials: 'same-origin' }); return r.json(); }
  async function find() {
    const q = $('#afQuery').value.trim(); if (!q) return;
    $('#afMsg').textContent = 'Searching…'; $('#afResults').innerHTML = '';
    try {
      const j = await getJson('?a=meta_search&q=' + encodeURIComponent(q));
      if (!j.ok) { $('#afMsg').textContent = j.error; return; }
      if (!j.results.length) { $('#afMsg').textContent = 'No matches found.'; return; }
      $('#afMsg').textContent = 'Choose the right one:';
      $('#afResults').innerHTML = j.results.map((r, i) =>
        '<button type="button" class="af-item" data-i="' + i + '">' + (r.poster ? '<img src="' + esc(r.poster) + '" alt="">' : '<img alt="">') +
        '<span><b>' + esc(r.title) + '</b><span class="muted small">' + esc([r.year, r.type === 'tv' ? 'Series' : 'Movie', r.imdb].filter(Boolean).join(' · ')) + '</span></span></button>').join('');
      document.querySelectorAll('.af-item').forEach(b => b.addEventListener('click', () => pick(j.results[+b.dataset.i])));
    } catch (e) { $('#afMsg').textContent = 'Lookup failed: ' + e.message; }
  }
  async function pick(r) {
    $('#afResults').innerHTML = ''; $('#afMsg').textContent = 'Getting details…';
    try {
      const j = await getJson('?a=meta_details&imdb=' + encodeURIComponent(r.imdb || '') + '&tmdb=' + (r.tmdb || 0) + '&type=' + encodeURIComponent(r.type || 'movie'));
      if (!j.ok) { $('#afMsg').textContent = j.error; return; }
      const m = j.meta, set = (sel, v) => { if (v) $(sel).value = v; };
      set(F.name, m.title); set(F.image, m.poster); set(F.backdrop, m.backdrop); set(F.desc, m.overview); set(F.rating, m.rating);
      set(F.year, m.year); set(F.runtime, m.runtime); set(F.cert, m.certificate); set(F.genres, m.genres); set(F.cast, m.cast);
      set(F.imdb, m.imdb); set(F.trailer, m.trailer); setKind(m.kind === 'series' ? 'series' : ($('input[name=kind]:checked').value));
      syncPoster(); $('#afMsg').textContent = (j.note ? j.note + ' ' : '') + 'Filled in from ' + (m.imdb ? 'IMDb' : 'TMDB') + '. Check the details, then save.';
    } catch (e) { $('#afMsg').textContent = 'Lookup failed: ' + e.message; }
  }
  $('#afBtn').addEventListener('click', find);
  $('#afQuery').addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); find(); } });
}

/* ---------- episodes ---------- */
function openEpisode(id) {
  const e = id ? window.EPS[id] : null;
  $('#epTitle').textContent = e ? 'Edit episode' : 'Add episode';
  $('#e_id').value = e ? e.id : 0;
  if (e) { $('#e_season').value = e.season; $('#e_num').value = e.ep_number; $('#e_title').value = e.title; $('#e_url').value = e.video_url; }
  else { $('#e_title').value = ''; $('#e_url').value = ''; }
  openModal('#epModal'); setTimeout(() => $('#e_url').focus(), 50);
}
function openBulk() { openModal('#bulkModal'); }
function deleteEpisode(id) { if (confirm('Delete this episode?')) { $('#delEp_id').value = id; $('#delEp').submit(); } }
JS;
}
