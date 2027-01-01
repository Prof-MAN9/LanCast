#!/usr/bin/env python3
"""Extract remote media metadata as JSON for LanCast.

This replaces the Windows/VLC-specific launcher with a metadata-only CLI.
It requires yt-dlp to be installed in the Python runtime that runs this file.
"""

import argparse
import http.cookiejar
import importlib
import json
import math
import re
import sys
from urllib.parse import unquote, urlsplit, urlunsplit
from urllib.request import Request


class ExtractionError(Exception):
    """An actionable input, configuration, or extraction error."""


def normalize_url(value):
    value = value.strip().strip("\"'")
    if value[:5].casefold() == "vlcs:":
        value = unquote(value[5:]).lstrip("/")

    value = re.sub(r"^(https?):/+", r"\1://", value, flags=re.IGNORECASE)
    if not re.match(r"^https?://", value, flags=re.IGNORECASE):
        value = "https://" + value

    try:
        parsed = urlsplit(value)
    except ValueError as error:
        raise ExtractionError("Invalid media URL: " + str(error)) from error
    if parsed.scheme.casefold() not in ("http", "https") or not parsed.hostname:
        raise ExtractionError("The URL must use http:// or https:// and include a host.")
    return value


def parse_extractor_args(value):
    result = {}
    if not value:
        return result

    current_ie = None
    for part in value.split(";"):
        part = part.strip()
        if not part:
            continue
        if ":" in part and "=" not in part.split(":", 1)[0]:
            current_ie, part = part.split(":", 1)
            current_ie = current_ie.strip().lower()
        if not current_ie or "=" not in part:
            raise ExtractionError("Invalid --extractor-args value: " + value)

        key, raw_values = part.split("=", 1)
        key = key.strip()
        if not key:
            raise ExtractionError("Invalid --extractor-args value: " + value)
        values = [item for item in raw_values.split(",") if item]
        result.setdefault(current_ie, {}).setdefault(key, []).extend(values)
    return result


def load_cookie_jar(cookie_path):
    if not cookie_path:
        return None
    jar = http.cookiejar.MozillaCookieJar(cookie_path)
    try:
        jar.load(ignore_discard=True, ignore_expires=False)
    except (OSError, http.cookiejar.LoadError) as error:
        raise ExtractionError("Could not load the Netscape cookie file: " + str(error)) from error
    return jar


def _cookie_header(cookie_jar, url):
    if cookie_jar is None:
        return None
    request = Request(url)
    cookie_jar.add_cookie_header(request)
    return request.get_header("Cookie")


def _https_thumbnail(info):
    candidates = []
    thumbnail = info.get("thumbnail")
    if isinstance(thumbnail, str):
        candidates.append((thumbnail, 0, 0))
    for item in info.get("thumbnails") or []:
        if isinstance(item, dict) and isinstance(item.get("url"), str):
            width = _number(item.get("width"), int) or 0
            height = _number(item.get("height"), int) or 0
            candidates.append((item["url"], width, height))

    usable = []
    for url, width, height in candidates:
        try:
            parsed = urlsplit(url)
        except ValueError:
            continue
        if parsed.scheme.casefold() not in ("http", "https") or not parsed.hostname:
            continue
        if parsed.scheme.casefold() == "http":
            url = urlunsplit(("https", parsed.netloc, parsed.path, parsed.query, parsed.fragment))
            secure = 0
        else:
            secure = 1
        usable.append((secure, width * height, url))
    return max(usable, default=(0, 0, None))[2]


def _number(value, cast):
    if isinstance(value, bool):
        return None
    try:
        number = cast(value)
    except (TypeError, ValueError, OverflowError):
        return None
    if isinstance(number, float) and not math.isfinite(number):
        return None
    return number


def _format_entry(fmt, index, common_headers, cookie_jar):
    url = fmt.get("url")
    if not isinstance(url, str):
        return None
    try:
        parsed = urlsplit(url)
    except ValueError:
        return None
    if parsed.scheme.casefold() not in ("http", "https") or not parsed.hostname:
        return None

    headers = {}
    for source in (common_headers, fmt.get("http_headers") or {}):
        if isinstance(source, dict):
            headers.update(
                (str(key), str(value))
                for key, value in source.items()
                if key is not None and value is not None
            )
    cookie = _cookie_header(cookie_jar, url)
    if cookie:
        headers.setdefault("Cookie", cookie)

    protocol = fmt.get("protocol") or parsed.scheme.lower()
    extension = fmt.get("ext") or ("m3u8" if "m3u8" in protocol else "unknown")
    entry = {
        "url": url,
        "format_id": str(fmt.get("format_id") or "format-" + str(index)),
        "ext": str(extension),
        "protocol": str(protocol),
        "height": _number(fmt.get("height"), int),
        "vcodec": str(fmt.get("vcodec") or "none"),
        "acodec": str(fmt.get("acodec") or "none"),
        "fps": _number(fmt.get("fps"), float),
        "tbr": _number(fmt.get("tbr"), float),
        "http_headers": headers,
    }
    for key in ("filesize", "filesize_approx"):
        size = _number(fmt.get(key), int)
        if size is not None:
            entry[key] = size
    return entry


def build_payload(info, cookie_jar=None, common_headers=None):
    formats = []
    for index, fmt in enumerate(info.get("formats") or [], start=1):
        entry = _format_entry(fmt, index, common_headers or {}, cookie_jar)
        if entry is not None:
            formats.append(entry)

    thumbnail = _https_thumbnail(info)
    if thumbnail is None:
        raise ExtractionError("yt-dlp did not provide a usable HTTP(S) thumbnail URL.")
    title = info.get("title") or info.get("id") or "Untitled"
    return {
        "title": str(title).strip() or "Untitled",
        "thumbnail": thumbnail,
        "formats": formats,
    }


def _extract_info(url, params, youtube_download_error):
    from yt_dlp import YoutubeDL

    try:
        with YoutubeDL(params) as ydl:
            return ydl.extract_info(url, download=False)
    except youtube_download_error as first_error:
        extractor_args = params.get("extractor_args") or {}
        fallback_args = {
            key: value for key, value in extractor_args.items()
            if key.casefold() != "youtube"
        }
        if "youtube" not in {key.casefold() for key in extractor_args}:
            raise ExtractionError("yt-dlp extraction failed: " + str(first_error)) from first_error

        print(
            "Configured YouTube client failed; retrying with yt-dlp's default client selection.",
            file=sys.stderr,
        )
        fallback_params = dict(params)
        if fallback_args:
            fallback_params["extractor_args"] = fallback_args
        else:
            fallback_params.pop("extractor_args", None)
        try:
            with YoutubeDL(fallback_params) as ydl:
                return ydl.extract_info(url, download=False)
        except youtube_download_error as fallback_error:
            raise ExtractionError(
                "Extraction failed with the configured client and yt-dlp's default clients: "
                + str(fallback_error)
            ) from fallback_error


def _parse_args(argv):
    parser = argparse.ArgumentParser(
        description="Extract remote media metadata as LanCast-compatible JSON."
    )
    parser.add_argument("url", help="Webpage or media URL (vlcs: URLs are also accepted)")
    parser.add_argument("--no-playlist", action="store_true", default=True)
    parser.add_argument("--dump-single-json", action="store_true")
    parser.add_argument("--skip-download", action="store_true", default=True)
    parser.add_argument("--ignore-no-formats-error", action="store_true", default=True)
    parser.add_argument("--no-check-certificates", action="store_true")
    parser.add_argument("--socket-timeout", type=float, default=8)
    parser.add_argument("--extractor-retries", type=int, default=1)
    parser.add_argument("--cookies", help="Netscape-format cookie file")
    parser.add_argument("--user-agent")
    parser.add_argument("--referer")
    parser.add_argument("--extractor-args")
    return parser.parse_args(argv)


def main(argv=None):
    args = _parse_args(argv)
    try:
        url = normalize_url(args.url)
        extractor_args = parse_extractor_args(args.extractor_args)
        cookie_jar = load_cookie_jar(args.cookies)
        request_headers = {}
        if args.user_agent:
            request_headers["User-Agent"] = args.user_agent
        if args.referer:
            request_headers["Referer"] = args.referer

        try:
            from yt_dlp.utils import DownloadError
        except ImportError as error:
            raise ExtractionError(
                "yt-dlp is not installed in this Python runtime. Install yt-dlp or run "
                "this script through LanCast's yt-dlp-enabled runtime."
            ) from error

        params = {
            "quiet": True,
            "noplaylist": True,
            "skip_download": True,
            "ignore_no_formats_error": args.ignore_no_formats_error,
            "nocheckcertificate": args.no_check_certificates,
            "socket_timeout": args.socket_timeout,
            "extractor_retries": args.extractor_retries,
            "http_headers": request_headers,
        }
        if args.cookies:
            params["cookiefile"] = args.cookies
        if extractor_args:
            params["extractor_args"] = extractor_args

        info = _extract_info(url, params, DownloadError)
        if not isinstance(info, dict):
            raise ExtractionError("yt-dlp returned no media metadata for this URL.")

        payload = build_payload(info, cookie_jar, request_headers)
        print(json.dumps(payload, ensure_ascii=False, separators=(",", ":")))
        return 0
    except ExtractionError as error:
        print("ERROR: " + str(error), file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
