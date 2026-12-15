# Anserini: Prebuilt Indexes

Anserini provides access to a number of prebuilt indexes.
This means that various indexes (inverted indexes, HNSW indexes, etc.) for common collections used in NLP and IR research have already been built and just need to be downloaded (from UWaterloo and Hugging Face servers), which Anserini will handle automatically for you.

Bindings for available prebuilt indexes can be found in the package [`io.anserini.index.prebuilt`](https://github.com/castorini/anserini/tree/master/src/main/java/io/anserini/index/prebuilt) in the appropriate class, e.g., [`PrebuiltInvertedIndex`](https://github.com/castorini/anserini/blob/master/src/main/java/io/anserini/index/prebuilt/PrebuiltInvertedIndex.java) for inverted indexes.
For example, if you specify `-index msmarco-v1-passage`, Anserini knows that you mean the Lucene index of the MS MARCO V1 passage corpus.
It will then download the index from the specified location(s) and cache it locally.
All of this happens auto-magically!

## Getting Started

To download a prebuilt index and view its statistics, you can use the following command:

```bash
bin/run.sh io.anserini.index.IndexReaderUtils -index cacm -stats
```

The output of the above command will look something like this:

```text
Index statistics
----------------
documents:             3204
documents (non-empty): 3204
unique terms:          14363
total terms:           320968
index_path:            /home/jimmylin/.cache/pyserini/indexes/lucene-index.cacm.20221005.252b5e.cfe14d543c6a27f4d742fb2d0099b8e0
total_size:            2.9 MB
```

Note that for inverted indexes, unless the underlying index was built with the `-optimize` option (i.e., merging all index segments into a single segment), `unique terms` will show -1.
Nope, that's not a bug.

## Available Prebuilt Indexes

Metadata for prebuilt indexes is stored in a separate repo called [`castorini/prebuilt-indexes`](https://github.com/castorini/prebuilt-indexes).
Browse the canonical [Lucene index catalog](https://github.com/castorini/prebuilt-indexes/blob/main/docs/catalog/lucene.md) for available inverted, impact, flat vector, and HNSW indexes.

Available indexes depend on your installed Anserini version: the `PrebuiltIndex` class [pins a specific commit id](https://github.com/castorini/anserini/blob/master/src/main/java/io/anserini/index/prebuilt/PrebuiltIndex.java#L42) for fetching metadata.

## Managing Indexes

Downloaded indexes are stored in the first matching cache location:

1. If the system property `pyserini.cache` is set, downloaded indexes are stored in `indexes/` under that base cache directory.
2. Otherwise, if the environment variable `$PYSERINI_CACHE` is set, downloaded indexes are stored in `indexes/` under that base cache directory.
3. Otherwise, if a `.cache/` directory exists in the current working directory, downloaded indexes are stored in `.cache/pyserini/indexes/` under the current working directory.
4. Otherwise, downloaded indexes are stored in `~/.cache/pyserini/indexes/`.

Yes, `pyserini`, that's not a bug &mdash; this is so prebuilt indexes can be shared between Pyserini and Anserini.

Another helpful tip is to download and manage the indexes by hand.
As an example, from the metadata in [`msmarco-v1-passage-inverted.json`](https://github.com/castorini/prebuilt-indexes/blob/main/lucene/msmarco-v1-passage-inverted.json), you can see that `msmarco-v1-passage` can be downloaded from:

```text
https://huggingface.co/datasets/castorini/prebuilt-indexes-msmarco-v1/resolve/main/passage/original/lucene-inverted/tf/lucene-inverted.msmarco-v1-passage.20221004.252b5e.tar.gz
```

The tarball has an MD5 checksum of `678876e8c99a89933d553609a0fd8793`.

You can download, verify, unpack, and put the index anywhere you want.
With `-index /path/to/index/`, you'll get exactly the same run output as `-index msmarco-v1-passage`, except now you've got fine-grained control over managing the index.

By manually managing indexes, you can share indexes between multiple users to conserve space.
The schema of the index location in `~/.cache/pyserini/indexes/` is the tarball name (after unpacking), followed by a dot and the checksum, so `msmarco-v1-passage` lives in the following location (by default):

```text
~/.cache/pyserini/indexes/lucene-inverted.msmarco-v1-passage.20221004.252b5e.678876e8c99a89933d553609a0fd8793
```

You can download the index once, put it in a common location, and have each user symlink to the actual index location.

## Recovering from Partial Downloads

A common issue is recovering from partial downloads, for example, if you abort the downloading of a large index tarball.
In the standard flow, Anserini downloads the tarball from the servers, verifies the checksum, and then unpacks the tarball.
If this process is interrupted, you'll end up in an inconsistent state.

To recover, go to `~/.cache/pyserini/indexes/` or your custom cache directory and remove any tarballs (i.e., `.tar.gz` files).
If there are any partially unpacked indexes, remove those also.
Then start over (e.g., rerun the command you were running before).
