#!/usr/bin/env python3
"""Extract remote media metadata as yt-dlp --dump-single-json-compatible JSON.

This is a standalone reference/test helper, not an Android entry point.
It requires yt-dlp to be installed in the Python runtime that runs this file.
"""

import argparse
import json
import re
import sys
from urllib.parse import unquote, urlsplit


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


def _extract_info(url, params, youtube_download_error):
    from yt_dlp import YoutubeDL

    def extract(params):
        with YoutubeDL(params) as ydl:
            info = ydl.extract_info(url, download=False)
            ydl.post_extract(info)
            return ydl.sanitize_info(info)

    try:
        return extract(params)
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
            return extract(fallback_params)
        except youtube_download_error as fallback_error:
            raise ExtractionError(
                "Extraction failed with the configured client and yt-dlp's default clients: "
                + str(fallback_error)
            ) from fallback_error


def _parse_args(argv):
    parser = argparse.ArgumentParser(
        description="Extract media metadata as yt-dlp --dump-single-json-compatible JSON."
    )
    parser.add_argument("url", help="Webpage or media URL (vlcs: URLs are also accepted)")
    parser.add_argument("--no-playlist", action="store_true", default=True)
    parser.add_argument(
        "--dump-single-json",
        action="store_true",
        help="Accepted for CLI compatibility; this script always emits one JSON object.",
    )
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
        print(json.dumps(info))
        return 0
    except ExtractionError as error:
        print("ERROR: " + str(error), file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
