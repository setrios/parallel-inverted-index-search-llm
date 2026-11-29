# Parallel inverted index search with LLM query expansion

A search server for a large set of English books. The inverted index is built in
parallel by our own thread pool and stored in our own thread-safe data structure.
Before searching, the query is expanded with synonyms by a local LLM (Ollama).
Results are available over a REST API and a WebSocket, with a command-line client
and a small web page.

## Requirements

- Docker with Docker Compose
- about 10 GB of free RAM (server up to 6 GB, Ollama about 2.5 GB)
- Python 3 (for the CLI client and the benchmark scripts)
- JDK 25 (for tests and run without Docker)

## 1. Dataset

The `data/` folder is in the repository, so nothing has to be downloaded. It has 5378 English
books (2.1 GB, UTF-8) from [PG-19](https://github.com/google-deepmind/pg19), a DeepMind dataset
of Project Gutenberg books published before 1919. A file is named by its book id, for example
`11.txt` is "Alice's Adventures in Wonderland". Titles of all books are in `metadata.csv` of PG-19.

Format: one plain text file `*.txt` per document, UTF-8, English. The file name is the `doc_id` in search results.
`docker compose` mounts `./data` into the server container as `/data` (read only, variable `DATA_DIR`).
The server indexes all `*.txt` files there, so you can also put your own English `.txt` files in `data/`.

Numbers about the dataset (words per book, index size):

```bash
python3 scripts/dataset_stats.py
```

## 2. Start

```bash
docker compose up --build -d
```

This starts three containers:

- `ollama` - the LLM server
- `ollama-pull` - downloads the model `llama3.2:3b` (about 2 GB) on the first start and exits
- `server` - our search server on port 8080, it starts after the model is ready

Check that everything works:

```bash
./cli/search --health
```

Stop: `docker compose down`.

## 3. Usage

The index is kept in memory, so build it after every start of the server:

```bash
./cli/search --index 8        # build the index with 8 threads
./cli/search --stats          # number of documents, build time, threads
./cli/search "dracula"        # search
./cli/search --help
```

The CLI uses `http://localhost:8080` by default, another address can be set with
`--server` or the `SEARCH_SERVER` variable.

Web UI: open `http://localhost:8080/` in a browser.

## 4. API

All requests and answers are JSON. Types: `string`, `int`, `number` (double), `bool`.

### GET /api/health

Answer `200`:

| Field | Type | Meaning |
|---|---|---|
| `status` | string | always `"ok"` |
| `ollama` | bool | `true` if Ollama answers |

```json
{"status": "ok", "ollama": true}
```

### POST /api/index

Builds a new index from `data/`. The old index is used for search until the new one is ready.

Request:

| Field | Type | Meaning |
|---|---|---|
| `threads` | int | number of threads, from 1 to 64 |

Answer `200`:

| Field | Type | Meaning |
|---|---|---|
| `status` | string | `"ok"` |
| `documents_indexed` | int | number of documents in the index |
| `time_ms` | int | build time in milliseconds |

```json
{"threads": 8}
{"status": "ok", "documents_indexed": 5378, "time_ms": 14577}
```

### POST /api/search

Request:

| Field | Type | Meaning |
|---|---|---|
| `query` | string | search text |
| `mode` | string | only `"keyword"`, can be left out |

Answer `200`:

| Field | Type | Meaning |
|---|---|---|
| `results` | array | up to 10 results, best first |
| `results[].doc_id` | string | file name, for example `"10150.txt"` |
| `results[].score` | number | score divided by the best score, so the first one is `1.0` |
| `results[].snippet` | string | about 200 characters of text around the first found word |
| `time_ms` | int | time of the whole request (with Ollama) in milliseconds |

```json
{"query": "dracula", "mode": "keyword"}
{"results": [{"doc_id": "10150.txt", "score": 1.0, "snippet": "..."}], "time_ms": 1174}
```

Before the index is built, or for an empty query, `results` is `[]`.

### GET /api/stats

Answer `200` (all `0` before the first build):

| Field | Type | Meaning |
|---|---|---|
| `documents` | int | number of documents in the index |
| `index_build_time_ms` | int | time of the last build in milliseconds |
| `threads_used` | int | threads of the last build |

```json
{"documents": 5378, "index_build_time_ms": 14577, "threads_used": 8}
```

### Errors

| Code | When |
|---|---|
| 400 | `threads` not from 1 to 64, `mode` is not `"keyword"` |
| 409 | `/api/index` while another build is running |
| 500 | a file could not be read, the build failed |

```json
{"status": "error", "error": "number of threads must be from 1 to 64"}
```

### WebSocket /ws/search

Address: `ws://localhost:8080/ws/search`. The client sends one message per search:

```json
{"query": "dracula"}
```

The server answers with one message per stage. Every message has `stage` (string) and, except `done`, `data` (object):

| `stage` | `data` fields | When |
|---|---|---|
| `query_expansion` | `original` (string), `expanded_terms` (array of string) | after the answer of Ollama |
| `keyword_search` | `results` (array, same as in `/api/search`), `time_ms` (int, time of this stage only) | after the search in the index |
| `error` | `message` (string) | if something failed, comes instead of the remaining stages |
| `done` | no `data` | always the last message |

```json
{"stage": "query_expansion", "data": {"original": "dracula", "expanded_terms": ["vampire", "count", "nosferatu", "bloodsucker", "undead"]}}
{"stage": "keyword_search", "data": {"results": [{"doc_id": "10150.txt", "score": 1.0, "snippet": "..."}], "time_ms": 35}}
{"stage": "done"}
```

The same connection can be used for more searches.

### Ranking

Search returns the 10 best documents, ranked by BM25. It is like TF-IDF (Term Frequency – Inverse Document Frequency), but repeats of a word add less and less, and long books do not win just because they are long. All words added by the LLM together count as half of one word from the query.
If Ollama is not available, the search still works, just without expansion.

## 5. Tests

```bash
cd server
./mvnw test
```

## 6. Running the server without Docker

```bash
docker compose up -d ollama ollama-pull   # only Ollama in Docker
cd server
./mvnw spring-boot:run                    # reads ../data, uses -Xmx6g from pom.xml
```

## 7. Scalability research

Scripts are in `scripts/`, results (CSV, charts, test machine) in `docs/research/`.

```bash
python3 -m venv scripts/.venv
source scripts/.venv/bin/activate
pip install -r scripts/requirements.txt     # matplotlib for the charts
python scripts/bench_index.py               # build time for 1..16 threads
docker compose stop ollama
python scripts/bench_search.py no_ollama    # search throughput without the LLM
docker compose start ollama
python scripts/bench_search.py with_ollama  # with the LLM
python scripts/plot_results.py              # charts
python scripts/ranking_experiment.py > docs/research/ranking_experiment.txt   # TF-IDF vs BM25
```

Results on Intel i5-10600KF with 16GB RAM 3200MHz:

- index build: 64.7s on 1 thread, 11.6s on 12 threads (5.6 times faster). 16 threads is slower again
- search without the LLM: up to about 170 requests per second
- search with the LLM: about 1.2 requests per second, as Ollama answers one request at a time (and was tested on CPU)
- index in memory: about 0.55 GB
- ranking on 10 queries with known books: BM25 finds 9 of them in the top 10, TF-IDF only 6.
  Without the LLM words BM25 finds all 10, so the expansion does not help when you look for a certain book

## 8. Project structure

```
server/            Spring Boot server
  concurrent/      ThreadPool
  index/           InvertedIndex (own hash table TermTable + PostingList), DocumentStore, Tokenizer, IndexingService
  search/          SearchService, Ranker (BM25), SnippetBuilder
  ollama/          OllamaClient, QueryExpander
  api/             REST controllers, WebSocket handler
  resources/static/index.html   web UI
cli/search         command-line client
data/              dataset (5378 books from PG-19)
scripts/           dataset statistics, benchmark and chart scripts
docs/uml/          UML diagrams
docs/research/     benchmark results and charts
docker-compose.yml
```

Commit style [Conventional Commits](https://www.conventionalcommits.org/), see `CONTRIBRULES.md`.
