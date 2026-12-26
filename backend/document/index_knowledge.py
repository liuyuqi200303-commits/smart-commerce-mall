"""Build a fresh knowledge index and atomically switch the read alias."""
import json
import os
from pathlib import Path
import sys
from urllib.request import Request, urlopen
from uuid import uuid4

ES = os.getenv("MALL_KNOWLEDGE_ES", "http://127.0.0.1:9200").rstrip("/")
ALIAS = "mall-shopping-knowledge"


def post(url, data, method="POST", headers=None):
    request = Request(url, None if data is None else json.dumps(data).encode(), method=method,
                      headers={"Content-Type": "application/json", **(headers or {})})
    with urlopen(request, timeout=40) as response:
        return json.load(response)


def chunks(folder):
    for path in sorted(folder.rglob("*")):
        if path.is_symlink() or not path.is_file() or path.suffix.lower() not in (".md", ".txt"):
            continue
        source = path.relative_to(folder).as_posix()
        number = 0
        heading = ""
        for paragraph in path.read_text(encoding="utf-8-sig").split("\n\n"):
            paragraph = paragraph.strip()
            if paragraph.startswith("#"):
                heading, _, paragraph = paragraph.partition("\n")
            while paragraph:
                number += 1
                yield {"source": source, "part": number, "text": (heading[:120] + "\n" + paragraph[:700]).strip()}
                paragraph = paragraph[640:] if len(paragraph) > 700 else ""


def main(folder):
    docs = list(chunks(folder))
    if not docs:
        raise ValueError("No text to index")
    endpoint = os.environ["MALL_SHOPPING_AGENT_BASE_URL"].rstrip("/") + "/v1/embeddings"
    headers = {"Authorization": "Bearer " + os.environ["MALL_SHOPPING_AGENT_API_KEY"]}
    for offset in range(0, len(docs), 10):
        batch = docs[offset:offset+10]
        result = post(endpoint, {"model": "text-embedding-v4", "dimensions": 512,
                                 "input": [doc["text"] for doc in batch]}, headers=headers)
        for row in result["data"]:
            batch[row["index"]]["vector"] = row["embedding"]
    index = ALIAS + "-" + uuid4().hex
    fields = {"text": {"type": "text", "analyzer": "ik_max_word", "search_analyzer": "ik_smart"},
              "vector": {"type": "dense_vector", "dims": 512}}
    post(f"{ES}/{index}", {"mappings": {"properties": fields}}, "PUT")
    for number, doc in enumerate(docs):
        if len(doc["vector"]) != 512:
            raise ValueError("Missing embedding")
        post(f"{ES}/{index}/_doc/{number}", doc, "PUT")
    post(f"{ES}/{index}/_refresh", None)
    post(ES + "/_aliases", {"actions": [
        {"remove": {"index": ALIAS + "-*", "alias": ALIAS, "must_exist": False}},
        {"add": {"index": index, "alias": ALIAS}}]})
    print("Indexed", len(docs), "chunks")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
