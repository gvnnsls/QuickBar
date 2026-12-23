"""Rebuild the English fallback from pinned public dictionary files."""
import collections
import gzip
import hashlib
from pathlib import Path
import struct
import unicodedata
import urllib.request
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/assets/dictionaries"
ASSETS.mkdir(parents=True, exist_ok=True)


def source(name, url, digest):
    path = ROOT / ".tools" / name
    path.parent.mkdir(exist_ok=True)
    if not path.exists():
        urllib.request.urlretrieve(url, path)
    if hashlib.sha256(path.read_bytes()).hexdigest().upper() != digest:
        raise ValueError(f"Changed source {name}. Review its contents and license before updating hash.")
    return path


def english(path):
    words = collections.defaultdict(list)
    definitions = {}
    with gzip.open(path) as data:
        for _, node in ET.iterparse(data):
            if node.tag == 'LexicalEntry':
                word = node.find('Lemma').attrib['writtenForm']
                words[word].extend(s.attrib["synset"] for s in node.findall('Sense'))
                node.clear()
            elif node.tag == 'Synset':
                definitions[node.attrib["id"]] = node.findtext("Definition")
                node.clear()
    for word, senses in words.items():
        for sense in senses:
            if definitions.get(sense):
                yield word, definitions[sense]


def clean(s):
    return " ".join(s.split())


def fold(s):
    return "".join(c for c in unicodedata.normalize("NFD", s.lower()) if not unicodedata.category(c).startswith("M"))


def pack(lang, entries):
    words = collections.defaultdict(list)
    for w, d in entries:
        word, definition = clean(w), clean(d)
        if word and definition and definition not in words[word]:
            words[word].append(definition)
    buckets = [[] for _ in range(512)]
    for word, definitions in sorted(words.items()):
        key = fold(word)
        bucket = 0
        for c in key:
            bucket = (31 * bucket + ord(c)) % 512
        buckets[bucket].append("\t".join([key, word, "\u2028".join(definitions)]) + "\n")
    chunks = [gzip.compress("".join(lines).encode(), compresslevel=7, mtime=0) for lines in buckets]
    with (ASSETS / (lang + ".qbd")).open("wb") as out:
        offset = 513 * 4
        for chunk in chunks:
            out.write(struct.pack(">I", offset))
            offset += len(chunk)
        out.write(struct.pack(">I", offset))
        out.writelines(chunks)
    print(lang, len(words), "words", offset, "bytes")


en = source("english-wordnet-2025.xml.gz", "https://en-word.net/static/english-wordnet-2025.xml.gz",
            "9CA6D1DCB75F822FDD66617F7D9DA48142ACE38DD544D6AD5E2FECA1674AD3FE")
pack("en", english(en))
