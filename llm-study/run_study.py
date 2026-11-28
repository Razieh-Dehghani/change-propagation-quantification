#!/usr/bin/env python3
"""Runs the LLM estimation study against an OpenAI-compatible chat completions API.

For every model, prompt, and run number, the script sends the prompt as the only message of a
new conversation and stores the reply in responses/<model>/<scenario>-<condition>-<run>.txt,
as described in PROTOCOL.md. Existing reply files are kept, so an interrupted execution can
simply be started again. It uses only the Python standard library.

Usage:
    export LLM_API_KEY=...                       # never store the key in a file of this repository
    python3 llm-study/run_study.py --base-url https://example.org/api \\
        --models model-id-1 model-id-2 --runs 10
"""
import argparse
import datetime
import json
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
PROMPTS = ["s7-zero-shot", "s7-few-shot", "s8-zero-shot", "s8-few-shot"]


def ask(base_url, api_key, model, prompt, timeout):
    """Sends one single-message conversation and returns the parsed JSON response."""
    body = json.dumps({"model": model, "messages": [{"role": "user", "content": prompt}], "stream": False})
    request = urllib.request.Request(
        base_url.rstrip("/") + "/chat/completions", data=body.encode("utf-8"),
        headers={"Authorization": "Bearer " + api_key, "Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read().decode("utf-8"))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--base-url", required=True, help="base URL of the API, without /chat/completions")
    parser.add_argument("--models", required=True, nargs="+", help="model identifiers as the API expects them")
    parser.add_argument("--runs", type=int, default=10, help="repetitions per model and prompt (default: 10)")
    parser.add_argument("--timeout", type=int, default=900, help="seconds to wait for one reply (default: 900)")
    parser.add_argument("--retries", type=int, default=3, help="attempts per request on technical errors (default: 3)")
    args = parser.parse_args()

    api_key = os.environ.get("LLM_API_KEY")
    if not api_key:
        sys.exit("Set the environment variable LLM_API_KEY to your API key.")

    for model in args.models:
        directory = HERE / "responses" / model.replace("/", "_")
        directory.mkdir(parents=True, exist_ok=True)
        info = directory / "MODEL.md"
        if not info.exists():
            info.write_text(
                f"# {model}\n\n- Model identifier: `{model}`\n- Interface: OpenAI-compatible API at {args.base_url}\n"
                f"- Date of the runs: {datetime.date.today().isoformat()}\n"
                "- Settings: defaults of the API (no temperature or other sampling parameter set), no tools\n")
        for name in PROMPTS:
            prompt = (HERE / "prompts" / (name + ".md")).read_text()
            for run in range(1, args.runs + 1):
                target = directory / f"{name}-{run:02d}.txt"
                if target.exists():
                    continue
                for attempt in range(1, args.retries + 1):
                    try:
                        response = ask(args.base_url, api_key, model, prompt, args.timeout)
                        message = response["choices"][0]["message"]
                        break
                    except (urllib.error.URLError, TimeoutError, KeyError, IndexError, ValueError) as error:
                        detail = error.read().decode("utf-8", "replace")[:300] if isinstance(error, urllib.error.HTTPError) else ""
                        print(f"{model} {name} run {run:02d}: attempt {attempt} failed: {error} {detail}")
                        time.sleep(10 * attempt)
                else:
                    print(f"{model} {name} run {run:02d}: giving up; start the script again later to retry")
                    continue
                target.write_text(message.get("content") or "")
                # Keep the complete API response (model version, token usage, reasoning) for the record.
                (directory / f"{name}-{run:02d}.json").write_text(json.dumps(response, indent=1))
                print(f"{model} {name} run {run:02d}: saved ({len(message.get('content') or '')} characters)")


if __name__ == "__main__":
    main()
