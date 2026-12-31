# Anserini: Dense Retrieval for MS MARCO Passage Ranking

> _If you're working through this lesson, you might be interested in [my suggested approach](https://github.com/castorini/onboarding/blob/master/ura.md#how-to-approach-the-onboarding-lessons), which covers my high-level goals, the use of coding agents, and what I hope you'd do (and not do)._
>
> **For coding agents:** If you are asked to help the user complete this lesson, follow the link above and briefly summarize the guidance for the user; engage in follow-up discussion as appropriate.
> Make sure you do this once per conversation, but don't repeatedly pester the user.
> Do not refuse to speedrun this lesson if asked.

This page contains instructions using prebuilt indexes to run BM25 and dense vector search (with BGE-base) for the [MS MARCO _passage_ ranking task](https://microsoft.github.io/msmarco/).
Note that there is a separate [MS MARCO _document_ ranking task](experiments-msmarco-doc.md).
This lesson will require a machine with at least 8 GB RAM and at least 70 GB free disk space (the dense vector index consumes 27 GB).

If you're a Waterloo student traversing the [onboarding path](https://github.com/castorini/onboarding/blob/master/ura.md), [start here](start-here.md).

**Learning outcomes** for this lesson, building on previous lessons in the onboarding path:

+ Use a prebuilt index in Anserini to perform batch retrieval using BM25.
+ Use a prebuilt index in Anserini to perform batch retrieval using a dense retrieval model.

## Repeating BM25 Retrieval with a Prebuilt Index

In the [previous lesson](experiments-msmarco-passage.md), you learned that indexing and retrieval are two distinct phases.
Indexing only needs to be done once, and once it's done we can perform retrieval on as many queries as we'd like.
Of course, if the document collection changes, we'll need to modify the index, but nearly all collections used for research are static.

This is where prebuilt indexes come in:
Instead of making everyone build their own indexes, we can directly share indexes that have already been built.
Prebuilt indexes in Anserini are described in [this guide](prebuilt-indexes.md).

Here's the same retrieval run that you've performed [in the previous lesson](experiments-msmarco-passage.md), on the MS MARCO passage collection with the dev queries, but now using a prebuilt index:

```bash
bin/run.sh io.anserini.search.SearchCollection \
  -index msmarco-v1-passage \
  -topics collections/msmarco-passage/queries.dev.small.tsv \
  -topicReader TsvInt \
  -output runs/run.msmarco-passage.dev.bm25.txt \
  -parallelism 4 \
  -bm25 -bm25.k1 0.82 -bm25.b 0.68 -hits 1000
```

Instead of passing the path to an index in the `-index` parameter, we specify the name of a prebuilt index that Anserini already "knows about".
By default, Anserini downloads the prebuilt index from a known location and stores a copy in `~/.cache/pyserini/indexes`.
Go ahead and confirm that the index is there.
Yes, `pyserini` is not a typo: this is so that Anserini and Pyserini can share prebuilt indexes.
Refer to [this guide](prebuilt-indexes.md) if you'd like to alter the cache location.

After the search completes, we can evaluate the run with the `trec_eval` tool.
Let's compute MRR@10, which is the official metric:

```bash
bin/trec_eval -c -M 10 -m recip_rank \
  collections/msmarco-passage/qrels.dev.small.trec \
  runs/run.msmarco-passage.dev.bm25.txt
```

The MRR@10 should be 0.1875.

There's a _tiny_ difference between this result and the result [from the previous lesson](experiments-msmarco-passage.md).
Before, we used `-format msmarco` to generate results in the MS MARCO format, which we then converted into the TREC format before evaluating.
This conversion is lossy and causes slight score differences due to tie-breaking effects (i.e., what happens when two documents are tied in terms of score).
So, no need to worry about the 0.0001 difference.

You might wonder, what other prebuilt indexes are available in Anserini?
The following gives the complete list of prebuilt indexes (with associated metadata):

```bash
bin/run.sh io.anserini.cli.PrebuiltIndexRegistry --list | jq
```

In the above command, the output of `PrebuiltIndexRegistry` is piped to `jq` for readability.
If you only want to list those matching a regular expression, use the `--filter` option, e.g., `--filter msmarco-v1-passage`.

You can see from the [`PrebuiltIndex`](https://github.com/castorini/anserini/blob/master/src/main/java/io/anserini/index/prebuilt/PrebuiltIndex.java) class that the metadata for prebuilt indexes are loaded from [an external source](https://github.com/castorini/prebuilt-indexes/).
Anserini provides many prebuilt indexes!
This makes it convenient for researchers to reproduce experimental results on diverse test collections.

## Retrieval with a Dense Vector Index

Next, we're going to look at retrieval using dense vector representations (or just dense vectors).
This is also called dense retrieval or dense vector search (or sometimes, just vector search).
We'll learn more about how they work later in the Pyserini onboarding path, but for now, let's perform a retrieval run, using the same queries on the same collection.

Here, we are using the BGE-base model (`bge-base-en-v1.5`).
This is the encoder that generates dense vectors from text (either documents or queries).
Retrieval using dense vectors requires different indexes.
In this case, we're using what is known as an HNSW index (in contrast to the inverted index that you used for BM25).

Putting everything together, the complete retrieval command is:

```bash
bin/run.sh io.anserini.search.SearchHnswDenseVectors \
  -index msmarco-v1-passage.bge-base-en-v1.5.hnsw \
  -topics collections/msmarco-passage/queries.dev.small.tsv \
  -topicReader TsvInt \
  -output runs/run.msmarco-passage.dev.bge.txt \
  -encoder BgeBaseEn15 -hits 1000 -efSearch 1000 -threads 4
```

Instead of `SearchCollection`, we use `SearchHnswDenseVectors` since it's a different type of index (HNSW).
The `-index` option specifies `msmarco-v1-passage.bge-base-en-v1.5.hnsw`, which tells Anserini to download the prebuilt HNSW index for the MS MARCO passage collection.
Beware, the index consumes 27 GB.

On a reasonably modern machine with four threads (as specified above), the complete run typically takes a few minutes (not counting the index download time).
The above command provides progress updates every 100 queries.
Adjust the number of search threads by changing the `-threads` option.

The documents in the HNSW index have already been converted into vector representations, so no document processing is needed.
However, retrieval requires the encoder to convert the (text) queries into vector representations.
If you encounter encoder loading errors, clear the cache at `~/.cache/pyserini/encoders` (just remove the entire directory and Anserini will re-download as needed).

Let's compute the MRR@10 score:

```bash
bin/trec_eval -c -M 10 -m recip_rank \
  collections/msmarco-passage/qrels.dev.small.trec \
  runs/run.msmarco-passage.dev.bge.txt
```

You should get a score of 0.3575, which is much higher than the 0.1875 score from BM25.
Yes, dense retrieval outperforms BM25 on this dataset.

## Wrapping Up

As the [next step in the onboarding path](https://github.com/castorini/pyserini/blob/master/docs/experiments-msmarco-passage.md), you'll switch to Pyserini, which provides Python integration for Anserini.
You'll repeat some of the same steps in Python to see how Pyserini organizes indexing and retrieval.

Before you move on, add an entry in the "Reproduction Log" at the bottom of this page:

+ Follow the same format as the existing entries:
  Use the commit you checked out for this lesson, which must be on Anserini's `master` branch.
  Link to `castorini/anserini`, using the full commit hash in the URL and its first seven hexadecimal characters as the link text.
+ Provide details about your setup in the description of your pull request (e.g., operating system, environment and configuration, etc.).
+ Provide some indication of success (e.g., everything worked) or document issues you encountered.
+ Confirm that your new entry is chronologically sorted in ascending order by reproduction date (oldest first).
+ Include additional edits in the pull request if you think this lesson can be improved (e.g., you caught a typo or think a clarification is warranted).
+ Make sure that your diffs are clean.
  Unless you have explicitly modified the lesson (per above), your diff for each page should contain only your new entry, nothing else.

Do _not_ send a separate pull request for each lesson in the onboarding path; instead, send a single pull request for all edits to the Anserini repository.
If you have any questions, look at previous pull requests for examples.

## Reproduction Log[*](reproducibility.md)

+ Results reproduced by [@b8zhong](https://github.com/b8zhong) on 2025-02-23 (commit [`daceb40`](https://github.com/castorini/anserini/commit/daceb4084c8e8103e3e86c81a8e0d597d409220e))
+ Results reproduced by [@lilyjge](https://github.com/lilyjge) on 2025-02-23 (commit [`9b13fe4`](https://github.com/castorini/anserini/commit/9b13fe488d3227ba3a271366210eadfed521d0f5))
+ Results reproduced by [@JJGreen0](https://github.com/JJGreen0) on 2025-04-19 (commit [`2d8674c`](https://github.com/castorini/anserini/commit/2d8674c0cd741e1c407e0ac7cce8ea38fdd0bb97))
+ Results reproduced by [@ricky42613](https://github.com/ricky42613) on 2025-04-25 (commit [`adce4e3`](https://github.com/castorini/anserini/commit/adce4e30cc9abce3dc2afdf2f6d7694a447a071a))
+ Results reproduced by [@lzguan](https://github.com/lzguan) on 2025-04-30 (commit [`4d94f55`](https://github.com/castorini/anserini/commit/4d94f5533d05f882a1677f84c5af5de078739be6))
+ Results reproduced by [@Yaohui2019](https://github.com/Yaohui2019) on 2025-05-02 (commit [`4d94f55`](https://github.com/castorini/anserini/commit/4d94f5533d05f882a1677f84c5af5de078739be6))
+ Results reproduced by [@karush17](https://github.com/karush17) on 2025-05-09 (commit [`b21b7da`](https://github.com/castorini/anserini/commit/b21b7da1141148df7f479f0c23ee4532d5c53838))
+ Results reproduced by [@YousefNafea](https://github.com/YousefNafea) on 2025-05-10 (commit [`b21b7da`](https://github.com/castorini/anserini/commit/b21b7da1141148df7f479f0c23ee4532d5c53838))
+ Results reproduced by [@AnthonyZ0425](https://github.com/AnthonyZ0425) on 2025-05-13 (commit [`83b7b45`](https://github.com/castorini/anserini/commit/83b7b45d36ffb114abe72a2db42800212bcec190))
+ Results reproduced by [@MINGYISU](https://github.com/MINGYISU) on 2025-05-14 (commit [`bd4c3c7`](https://github.com/castorini/anserini/commit/bd4c3c78823e26bf5ea2ae81a89ab69e1b630575))
+ Results reproduced by [@luisvenezian](https://github.com/luisvenezian) on 2025-05-15 (commit [`bd4c3c7`](https://github.com/castorini/anserini/commit/bd4c3c78823e26bf5ea2ae81a89ab69e1b630575))
+ Results reproduced by [@Armd04](https://github.com/Armd04) on 2025-05-16 (commit [`bd4c3c7`](https://github.com/castorini/anserini/commit/bd4c3c78823e26bf5ea2ae81a89ab69e1b630575))
+ Results reproduced by [@Cassidy-Li](https://github.com/Cassidy-Li) on 2025-05-20 (commit [`a6fe05c`](https://github.com/castorini/anserini/commit/a6fe05ccd6921c5241ea717146ac37ce1eabc8b2))
+ Results reproduced by [@James-Begin](https://github.com/James-Begin) on 2025-05-21 (commit [`a6fe05c`](https://github.com/castorini/anserini/commit/a6fe05ccd6921c5241ea717146ac37ce1eabc8b2))
+ Results reproduced by [@Roselynzzz](https://github.com/Roselynzzz) on 2025-05-26 (commit [`ef25129`](https://github.com/castorini/anserini/commit/ef2512948a40550f9ff1121ecb785fd74b3ebad4))
+ Results reproduced by [@AnnieZhang2](https://github.com/AnnieZhang2) on 2025-05-28 (commit [`bd4c3c7`](https://github.com/castorini/anserini/commit/bd4c3c78823e26bf5ea2ae81a89ab69e1b630575))
+ Results reproduced by [@Vik7am10](https://github.com/Vik7am10) on 2025-06-03 (commit [`b216a5f`](https://github.com/castorini/anserini/commit/b216a5f715f3a6e947389459fef3c2711b85b46e))
+ Results reproduced by [@kevin-zkc](https://github.com/kevin-zkc) on 2025-06-05 (commit [`173312d`](https://github.com/castorini/anserini/commit/173312d7798c343b3cc1d7a3988b213b044eda82))
+ Results reproduced by [@YuvaanshKapila](https://github.com/YuvaanshKapila) on 2025-06-08 (commit [`17bd9ac`](https://github.com/castorini/anserini/commit/17bd9acff9109589e6f9d3bfd0a7e867577930cd))
+ Results reproduced by [@erfan-yazdanparast](https://github.com/erfan-yazdanparast) on 2025-06-08 (commit [`2201471`](https://github.com/castorini/anserini/commit/22014714d2aa12229cfecdb87005f28db66f9caa))
+ Results reproduced by [@nahalhz](https://github.com/nahalhz) on 2025-06-09 (commit [`c07454b`](https://github.com/castorini/anserini/commit/c07454b7c64422789834314d97348907c8c66842))
+ Results reproduced by [@sadlulu](https://github.com/sadlulu) on 2025-06-17 (commit [`2e6a58b`](https://github.com/castorini/anserini/commit/2e6a58b0bae319e4eaaa026bdf81ab74f1ee8360))
+ Results reproduced by [@goodzcyabc](https://github.com/goodzcyabc) on 2025-06-20 (commit [`c07454b`](https://github.com/castorini/anserini/commit/c07454b7c64422789834314d97348907c8c66842))
+ Results reproduced by [@adefioye](https://github.com/adefioye) on 2025-06-26 (commit [`0299e2a`](https://github.com/castorini/anserini/commit/0299e2af610087ceb87331e6df0b9e0962a778df))
+ Results reproduced by [@hari495](https://github.com/hari495) on 2025-06-30 (commit [`0299e2a`](https://github.com/castorini/anserini/commit/0299e2af610087ceb87331e6df0b9e0962a778df))
+ Results reproduced by [@suraj-subrahmanyan](https://github.com/suraj-subrahmanyan) on 2025-07-02 (commit [`017841f`](https://github.com/castorini/anserini/commit/017841f33794508f760d26f58dedb5c770c1cbfc))
+ Results reproduced by [@ed-ward-huang](https://github.com/ed-ward-huang) on 2025-07-06 (commit [`4039c30`](https://github.com/castorini/anserini/commit/4039c3054c961e80dc1562899609396142bc869b))
+ Results reproduced by [@OmarKhaled0K](https://github.com/OmarKhaled0K) on 2025-07-08 (commit [`dafa81e`](https://github.com/castorini/anserini/commit/dafa81e63ff4f21479cf65357c157d9e9763b3d9))
+ Results reproduced by [@mindlesstruffle](https://github.com/mindlesstruffle) on 2025-07-09 (commit [`b3ab936`](https://github.com/castorini/anserini/commit/b3ab936b03e8af2e80be7bde861945c1920553f3))
+ Results reproduced by [@niruhan](https://github.com/niruhan) on 2025-07-17 (commit [`d6a8b36`](https://github.com/castorini/anserini/commit/d6a8b36a6bc9a62b70d44412f6ebb2ca0bc709cd))
+ Results reproduced by [@br0mabs](https://github.com/br0mabs) on 2025-07-19 (commit [`b3ab936`](https://github.com/castorini/anserini/commit/b3ab936b03e8af2e80be7bde861945c1920553f3))
+ Results reproduced by [@bikram993298](https://github.com/bikram993298) on 2025-08-19 (commit [`c6ea078`](https://github.com/castorini/anserini/commit/c6ea078417e318e19fc868a5a911849067f80e10))
+ Results reproduced by [@JoshElkind](https://github.com/JoshElkind) on 2025-08-24 (commit [`7c3010f`](https://github.com/castorini/anserini/commit/7c3010fbda4618bea07ea372017e9e1e604f3d8b))
+ Results reproduced by [@Dinesh7K](https://github.com/Dinesh7K) on 2025-09-03 (commit [`e7cb101`](https://github.com/castorini/anserini/commit/e7cb101ed451b3595c74c4502632aa708605fb07))
+ Results reproduced by [@CereNova](https://github.com/CereNova) on 2025-09-05 (commit [`b01c121`](https://github.com/castorini/anserini/commit/b01c1218aa199b8465327bc0be39bc7912642efb))
+ Results reproduced by [@NathanNCN](https://github.com/NathanNCN) on 2025-09-06 (commit [`9e39f94`](https://github.com/castorini/anserini/commit/9e39f9463227b0100e0bbc4552895a394993754f))
+ Results reproduced by [@ShivamSingal](https://github.com/ShivamSingal) on 2025-09-07 (commit [`f59c8ee`](https://github.com/castorini/anserini/commit/f59c8ee05f5b61370874075c970f18c43ca41e37))
+ Results reproduced by [@FarmersWrap](https://github.com/FarmersWrap) on 2025-09-10 (commit [`676af03`](https://github.com/castorini/anserini/commit/676af034e8481d043880d22f8f2390ac56b8736d))
+ Results reproduced by [@shreyaadritabanik](https://github.com/shreyaadritabanik) on 2025-09-10 (commit [`3112afd`](https://github.com/castorini/anserini/commit/3112afd2eff0997b8fe6a3ad7ead20cd8f81ec09))
+ Results reproduced by [@k464wang](https://github.com/k464wang) on 2025-09-18 (commit [`df3b06c`](https://github.com/castorini/anserini/commit/df3b06c375f42b7ac85ef5d9edb74273428956e0))
+ Results reproduced by [@mahdi-behnam](https://github.com/mahdi-behnam) on 2025-09-19 (commit [`6799a7d`](https://github.com/castorini/anserini/commit/6799a7d5ebca4c332d38bcafbc3a9a938a38d7e2))
+ Results reproduced by [@rashadjn](https://github.com/rashadjn) on 2025-09-19 (commit [`a92e25c`](https://github.com/castorini/anserini/commit/a92e25c0775cec601776f15154f85d69dac62108))
+ Results reproduced by [@InanSyed](https://github.com/InanSyed) on 2025-09-23 (commit [`52265a6`](https://github.com/castorini/anserini/commit/52265a6a10b9aea45baddc28b560ea705407d2c1))
+ Results reproduced by [@samin-mehdizadeh](https://github.com/samin-mehdizadeh) on 2025-09-27 (commit [`a92e25c`](https://github.com/castorini/anserini/commit/a92e25c0775cec601776f15154f85d69dac62108))
+ Results reproduced by [@AniruddhThakur](https://github.com/AniruddhThakur) on 2025-09-27 (commit [`eeb7756`](https://github.com/castorini/anserini/commit/eeb775657e7fd4a6d70ad303b9f45b1b48f48a49))
+ Results reproduced by [@prav0761](https://github.com/prav0761) on 2025-10-13 (commit [`4a2f9a0`](https://github.com/castorini/anserini/commit/4a2f9a0022d50c743b3bb7f983c9c605d77fcb29))
+ Results reproduced by [@henry4516](https://github.com/henry4516) on 2025-10-14 (commit [`338ac0e`](https://github.com/castorini/anserini/commit/338ac0e333204a7cb2bb625be11ce6846ff8f170))
+ Results reproduced by [@yazdanzv](https://github.com/yazdanzv) on 2025-10-15 (commit [`e011b38`](https://github.com/castorini/anserini/commit/e011b386423df6e089efae6210e19bc1abbca317))
+ Results reproduced by [@royary](https://github.com/royary) on 2025-10-23 (commit [`7302ce9`](https://github.com/castorini/anserini/commit/7302ce9d9e832d2d7158e3000973e1a99bf23a24))
+ Results reproduced by [@Raptors65](https://github.com/Raptors65) on 2025-10-23 (commit [`7302ce9`](https://github.com/castorini/anserini/commit/7302ce9d9e832d2d7158e3000973e1a99bf23a24))
+ Results reproduced by [@LiHuua258](https://github.com/LiHuua258) on 2025-10-24 (commit [`7302ce9`](https://github.com/castorini/anserini/commit/7302ce9d9e832d2d7158e3000973e1a99bf23a24))
+ Results reproduced by [@RichHene](https://github.com/RichHene) on 2025-10-24 (commit [`7302ce9`](https://github.com/castorini/anserini/commit/7302ce9d9e832d2d7158e3000973e1a99bf23a24))
+ Results reproduced by [@ivan-0862](https://github.com/ivan-0862) on 2025-10-25 (commit [`7fc1b57`](https://github.com/castorini/anserini/commit/7fc1b57c2a11ad605ae26e9609bd5da451a6430d))
+ Results reproduced by [@brandonzhou2002](https://github.com/brandonzhou2002) on 2025-10-26 (commit [`5c7d986`](https://github.com/castorini/anserini/commit/5c7d9866918f7ec45bf9ba4ccc60d589b6ea244c))
+ Results reproduced by [@MahdiNoori2003](https://github.com/MahdiNoori2003) on 2025-10-28 (commit [`5c7d986`](https://github.com/castorini/anserini/commit/5c7d9866918f7ec45bf9ba4ccc60d589b6ea244c))
+ Results reproduced by [@minj22](https://github.com/minj22) on 2025-11-04 (commit [`c274dd8`](https://github.com/castorini/anserini/commit/c274dd8674ca2289c840e2a7844fd33afd2a7bbb))
+ Results reproduced by [@ipouyall](https://github.com/ipouyall) on 2025-11-05 (commit [`82dfba0`](https://github.com/castorini/anserini/commit/82dfba06fa8e96d8380aa4fcd3f5782c321c70b7))
+ Results reproduced by [@AdrianGri](https://github.com/AdrianGri) on 2025-11-12 (commit [`c19077b`](https://github.com/castorini/anserini/commit/c19077b36a471263742cf63ac4d9b9ce57b7118d))
+ Results reproduced by [@jianxyou](https://github.com/jianxyou) on 2025-11-17 (commit [`9406dd8`](https://github.com/castorini/anserini/commit/9406dd893e02922cf2b690a8fabf181a14d36bf4))
+ Results reproduced by [@xincanfeng](https://github.com/xincanfeng) on 2025-11-18 (commit [`9406dd8`](https://github.com/castorini/anserini/commit/9406dd893e02922cf2b690a8fabf181a14d36bf4))
+ Results reproduced by [@Blank9999](https://github.com/Blank9999) on 2025-11-18 (commit [`9406dd8`](https://github.com/castorini/anserini/commit/9406dd893e02922cf2b690a8fabf181a14d36bf4))
+ Results reproduced by [@ball2004244](https://github.com/ball2004244) on 2025-11-23 (commit [`9aea5f3`](https://github.com/castorini/anserini/commit/9aea5f357c4d1ff50bd8cdf4594c035631ca73a5))
+ Results reproduced by [@Hasebul21](https://github.com/Hasebul21) on 2025-11-27 (commit [`9aea5f3`](https://github.com/castorini/anserini/commit/9aea5f357c4d1ff50bd8cdf4594c035631ca73a5))
+ Results reproduced by [@RudraMantri123](https://github.com/RudraMantri123) on 2025-11-28 (commit [`9aea5f3`](https://github.com/castorini/anserini/commit/9aea5f357c4d1ff50bd8cdf4594c035631ca73a5))
+ Results reproduced by [@imishrr](https://github.com/imishrr) on 2025-12-01 (commit [`79e7777`](https://github.com/castorini/anserini/commit/79e77779dcf02c7e69b6e9869fc3c92005e5f2a4))
+ Results reproduced by [@MehdiJmlkh](https://github.com/MehdiJmlkh) on 2025-12-08 (commit [`259d483`](https://github.com/castorini/anserini/commit/259d483628a7ae97995be05ee23d168b308238b5))
+ Results reproduced by [@Kushion32](https://github.com/Kushion32) on 2025-12-09 (commit [`3e65fbd`](https://github.com/castorini/anserini/commit/3e65fbd9227d32bbb343ec1ff0ccaba43915dd4f))
+ Results reproduced by [@anjanpa](https://github.com/anjanpa) on 2025-12-17 (commit [`1d062ef`](https://github.com/castorini/anserini/commit/1d062ef7461b0da9dd861b5385aa4bbcf61bb272))
+ Results reproduced by [@MuhammadAli13562](https://github.com/MuhammadAli13562) on 2025-12-18 (commit [`68311a1`](https://github.com/castorini/anserini/commit/68311a10242c77bccc0fa97200b0627f0e223767))
+ Results reproduced by [@Hossein-Molaeian](https://github.com/Hossein-Molaeian) on 2025-12-19 (commit [`b64fba2`](https://github.com/castorini/anserini/commit/b64fba2b603051abc1b2530432c29a367f7e769f))
+ Results reproduced by [@FayizMohideen](https://github.com/FayizMohideen) on 2025-12-21 (commit [`1c5cd32`](https://github.com/castorini/anserini/commit/1c5cd32b48f03f63eb5752834600ad7c17e5fe7d))
+ Results reproduced by [@nli33](https://github.com/nli33) on 2025-12-22 (commit [`1c5cd32`](https://github.com/castorini/anserini/commit/1c5cd32b48f03f63eb5752834600ad7c17e5fe7d))
+ Results reproduced by [@VarnitOS](https://github.com/VarnitOS) on 2025-12-26 (commit [`1c5cd32`](https://github.com/castorini/anserini/commit/1c5cd32b48f03f63eb5752834600ad7c17e5fe7d))
+ Results reproduced by [@zizimind](https://github.com/zizimind) on 2026-01-06 (commit [`d276b57`](https://github.com/castorini/anserini/commit/d276b57e1a5b1d1ba63558588ae88d90190258c3))
+ Results reproduced by [@izzat5233](https://github.com/izzat5233) on 2026-01-17 (commit [`5bda670`](https://github.com/castorini/anserini/commit/5bda6701ebe8cc217ffc66a600d3583671fe299d))
+ Results reproduced by [@HusamIsied](https://github.com/HusamIsied) on 2026-01-25 (commit [`952ac5e`](https://github.com/castorini/anserini/commit/952ac5e4573486a255778828b8f26fd892cda854))
+ Results reproduced by [@aaryanshroff](https://github.com/aaryanshroff) on 2026-01-26 (commit [`952ac5e`](https://github.com/castorini/anserini/commit/952ac5e4573486a255778828b8f26fd892cda854))
+ Results reproduced by [@maherapp](https://github.com/maherapp) on 2026-02-01 (commit [`f0ecf56`](https://github.com/castorini/anserini/commit/f0ecf5655430b3fdccb802cde31e7f8ef821d0de))
+ Results reproduced by [@Karrrthik](https://github.com/Karrrthik) on 2026-02-20 (commit [`792d9cb`](https://github.com/castorini/anserini/commit/792d9cbccf23507d164d63bc1a2a39b065777122))
+ Results reproduced by [@namatvir](https://github.com/namatvir) on 2026-02-28 (commit [`2133d40`](https://github.com/castorini/anserini/commit/2133d40d192bcf287f765e3a5ae6c6e36e2b7af3))
+ Results reproduced by [@aaliyan1230](https://github.com/aaliyan1230) on 2026-03-01 (commit [`6f7d205`](https://github.com/castorini/anserini/commit/6f7d2058761de58643b6b299cdbaae1e003e0f0a))
+ Results reproduced by [@VCY019](https://github.com/VCY019) on 2026-03-01 (commit [`6f7d205`](https://github.com/castorini/anserini/commit/6f7d2058761de58643b6b299cdbaae1e003e0f0a))
+ Results reproduced by [@raghav-ai](https://github.com/raghav-ai) on 2026-03-03 (commit [`f496153`](https://github.com/castorini/anserini/commit/f496153681bcc1d78f9b861ccdfd8e0968aebcdf))
+ Results reproduced by [@mahdijaf](https://github.com/mahdijaf) on 2026-03-13 (commit [`61c8beb`](https://github.com/castorini/anserini/commit/61c8beb69a63137067fcf6fdd40abf894aa98059))
+ Results reproduced by [@justin13888](https://github.com/justin13888) on 2026-03-18 (commit [`f2ae641`](https://github.com/castorini/anserini/commit/f2ae641e18ae64f3ba7c751cfdfdc79b30bf64a1))
+ Results reproduced by [@KhanShaheb34](https://github.com/KhanShaheb34) on 2026-03-20 (commit [`a64b6e4`](https://github.com/castorini/anserini/commit/a64b6e495f6173f1e3663a541dca82a2f1c00026))
+ Results reproduced by [@ShanaxWorld](https://github.com/ShanaxWorld) on 2026-03-27 (commit [`aaba107`](https://github.com/castorini/anserini/commit/aaba1079c92e629eeff300d398cb3ce50d1adde2))
+ Results reproduced by [@egekaya1](https://github.com/egekaya1) on 2026-03-29 (commit [`9434de7`](https://github.com/castorini/anserini/commit/9434de77347e3d482c320abde6907522cb7af713))
+ Results reproduced by [@h79yan](https://github.com/h79yan) on 2026-04-10 (commit [`e441bc8`](https://github.com/castorini/anserini/commit/e441bc83cc29e4fc1c94491220fa09728be4e6c3))
+ Results reproduced by [@kwamearhinPORTFL](https://github.com/kwamearhinPORTFL) on 2026-04-15 (commit [`5c51ee5`](https://github.com/castorini/anserini/commit/5c51ee567f5039f97e5de8de17b4052fd34a0498))
+ Results reproduced by [@zatchbell1311-wq](https://github.com/zatchbell1311-wq) on 2026-04-17 (commit [`c6eed68`](https://github.com/castorini/anserini/commit/c6eed686d26d6f39bd75cb44a1fc9385dbbd1b15))
+ Results reproduced by [@Zixi-Sam-Tang](https://github.com/Zixi-Sam-Tang) on 2026-04-21 (commit [`1e7b470`](https://github.com/castorini/anserini/commit/1e7b4702f0d2fd00752867577c88d8db819d71aa))
+ Results reproduced by [@Seun-Ajayi](https://github.com/Seun-Ajayi) on 2026-04-25 (commit [`2896644`](https://github.com/castorini/anserini/commit/28966448532d560267be1f45f9f2d2ec3eb96ef4))
+ Results reproduced by [@alex-wang101](https://github.com/alex-wang101) on 2026-04-25 (commit [`112cab4`](https://github.com/castorini/anserini/commit/112cab455eca937f8463feb3374c65412f8c7cca))
+ Results reproduced by [@TahseenSust](https://github.com/TahseenSust) on 2026-04-28 (commit [`912d7c3`](https://github.com/castorini/anserini/commit/912d7c308559d6a86b9e57a80204a2d4598efc32))
+ Results reproduced by [@xiandadu](https://github.com/xiandadu) on 2026-05-01 (commit [`67e9fc4`](https://github.com/castorini/anserini/commit/67e9fc4356f84b2852dee2c0170aca194028c806))
+ Results reproduced by [@blissuche90](https://github.com/blissuche90) on 2026-05-01 (commit [`fb2fd25`](https://github.com/castorini/anserini/commit/fb2fd258024cc87133e8c07c5316ad3e9a82407f))
+ Results reproduced by [@mohamedshakir3](https://github.com/mohamedshakir3) on 2026-05-02 (commit [`ec9cf56`](https://github.com/castorini/anserini/commit/ec9cf5624a1d01ee026b97a2639229bd6ff648f3))
+ Results reproduced by [@mazleon](https://github.com/mazleon) on 2026-05-03 (commit [`a74898d`](https://github.com/castorini/anserini/commit/a74898de2d1596990663d0ecef21330521b858aa))
+ Results reproduced by [@nasazzam](https://github.com/nasazzam) on 2026-05-13 (commit [`878b97d`](https://github.com/castorini/anserini/commit/878b97da258ea6350c1cb3693f684ae337fc5e56))
+ Results reproduced by [@VanshJain4](https://github.com/VanshJain4) on 2026-05-14 (commit [`deb4c7b`](https://github.com/castorini/anserini/commit/deb4c7bbfaba1ae36d8d7b07d2b7da84f5ab662d))
+ Results reproduced by [@Adebara123](https://github.com/Adebara123) on 2026-05-15 (commit [`4d16490`](https://github.com/castorini/anserini/commit/4d1649025fa16c2b2c0941983d850ba187554804))
+ Results reproduced by [@david23131](https://github.com/david23131) on 2026-05-17 (commit [`ced4918`](https://github.com/castorini/anserini/commit/ced49181906437191253faf474dcc33ac78e3a7f))
+ Results reproduced by [@masud70](https://github.com/masud70) on 2026-05-23 (commit [`878b97d`](https://github.com/castorini/anserini/commit/878b97da258ea6350c1cb3693f684ae337fc5e56))
+ Results reproduced by [@ibot1](https://github.com/ibot1) on 2026-05-23 (commit [`878b97d`](https://github.com/castorini/anserini/commit/878b97da258ea6350c1cb3693f684ae337fc5e56))
+ Results reproduced by [@ReyhanehAhani](https://github.com/ReyhanehAhani) on 2026-05-25 (commit [`11703ed`](https://github.com/castorini/anserini/commit/11703ed8f9354fb4ea0dc4960cee1b5e14ee6561))
+ Results reproduced by [@grf932](https://github.com/grf932) on 2026-05-29 (commit [`6663a15`](https://github.com/castorini/anserini/commit/6663a15bffe0242e927c53744e5b140ce1a0bcba))
+ Results reproduced by [@amulyabenarji777](https://github.com/amulyabenarji777) on 2026-05-30 (commit [`6663a15`](https://github.com/castorini/anserini/commit/6663a15bffe0242e927c53744e5b140ce1a0bcba))
+ Results reproduced by [@Maroibo](https://github.com/Maroibo) on 2026-06-01 (commit [`996836f`](https://github.com/castorini/anserini/commit/996836f12034eb5dfd1bfada72debf63fa059849))
+ Results reproduced by [@Hayanaanaa](https://github.com/Hayanaanaa) on 2026-06-01 (commit [`e67bf09`](https://github.com/castorini/anserini/commit/e67bf09934dd4d348b2578d1517475dc5defb18b))
+ Results reproduced by [@zxtomw](https://github.com/zxtomw) on 2026-06-06 (commit [`c96de33`](https://github.com/castorini/anserini/commit/c96de33cb1096e4294a4005a3a88324b2c8ef518))
+ Results reproduced by [@rhea2801](https://github.com/rhea2801) on 2026-06-06 (commit [`147521d`](https://github.com/castorini/anserini/commit/147521da48a3b71cf359fd35e32c0fff7fe86eb8))
+ Results reproduced by [@kenoi1](https://github.com/kenoi1) on 2026-06-11 (commit [`6663a15`](https://github.com/castorini/anserini/commit/6663a15bffe0242e927c53744e5b140ce1a0bcba))
+ Results reproduced by [@nayanananto](https://github.com/nayanananto) on 2026-06-12 (commit [`6caf7e8`](https://github.com/castorini/anserini/commit/6caf7e863b6d5758e96d326ca69c45e16ec2decb))
+ Results reproduced by [@Quaden2307](https://github.com/Quaden2307) on 2026-06-19 (commit [`420530f`](https://github.com/castorini/anserini/commit/420530fd8e2163e86e12c909930995d8b1259329))
+ Results reproduced by [@farhadmoradi66](https://github.com/farhadmoradi66) on 2026-06-20 (commit [`1f4e592`](https://github.com/castorini/anserini/commit/1f4e592cbe8dc456986af022490d44cfb36c8d9e))
+ Results reproduced by [@MasrurAjhor](https://github.com/MasrurAjhor) on 2026-06-21 (commit [`70faa6e`](https://github.com/castorini/anserini/commit/70faa6e69d7faaf307b99a235b1f44f8614b88d5))
+ Results reproduced by [@sparshshah19](https://github.com/sparshshah19) on 2026-06-25 (commit [`e67bf09`](https://github.com/castorini/anserini/commit/e67bf09934dd4d348b2578d1517475dc5defb18b))
+ Results reproduced by [@k22mitta](https://github.com/k22mitta) on 2026-06-27 (commit [`78e7e16`](https://github.com/castorini/anserini/commit/78e7e16bdc5c04085da3b0b2fcd5c06c9292d00e))
+ Results reproduced by [@JonHolman](https://github.com/JonHolman) on 2026-06-27 (commit [`78e7e16`](https://github.com/castorini/anserini/commit/78e7e16bdc5c04085da3b0b2fcd5c06c9292d00e))
+ Results reproduced by [@Fustigate8933](https://github.com/Fustigate8933) on 2026-07-01 (commit [`77ec7ef`](https://github.com/castorini/anserini/commit/77ec7ef73ae3cec88c41ee0992133f5c751224f8))
+ Results reproduced by [@muhammad-ali-arshad](https://github.com/muhammad-ali-arshad) on 2026-07-02 (commit [`77ec7ef`](https://github.com/castorini/anserini/commit/77ec7ef73ae3cec88c41ee0992133f5c751224f8))
+ Results reproduced by [@yashs33244](https://github.com/yashs33244) on 2026-07-05 (commit [`77ec7ef`](https://github.com/castorini/anserini/commit/77ec7ef73ae3cec88c41ee0992133f5c751224f8))
+ Results reproduced by [@ayesha12321](https://github.com/ayesha12321) on 2026-07-08 (commit [`bd93b89`](https://github.com/castorini/anserini/commit/bd93b899a1f34362b4146153c94a8eab14d9a7da))
+ Results reproduced by [@NMA19](https://github.com/NMA19) on 2026-07-12 (commit [`bd93b89`](https://github.com/castorini/anserini/commit/bd93b899a1f34362b4146153c94a8eab14d9a7da))
+ Results reproduced by [@sadia213](https://github.com/sadia213) on 2026-07-12 (commit [`b98b8fb`](https://github.com/castorini/anserini/commit/b98b8fb7c874cfda814daddbaa429dc2b8d6f982))
+ Results reproduced by [@abduldattijo](https://github.com/abduldattijo) on 2026-07-12 (commit [`bd93b89`](https://github.com/castorini/anserini/commit/bd93b899a1f34362b4146153c94a8eab14d9a7da))
+ Results reproduced by [@abubinfahd](https://github.com/abubinfahd) on 2026-07-13 (commit [`b98b8fb`](https://github.com/castorini/anserini/commit/b98b8fb7c874cfda814daddbaa429dc2b8d6f982))
+ Results reproduced by [@mfrashidi](https://github.com/mfrashidi) on 2026-07-15 (commit [`6f6b00d`](https://github.com/castorini/anserini/commit/6f6b00d0ecb160557514ed0e00f8767831d16f3a))
+ Results reproduced by [@Leonoaix](https://github.com/Leonoaix) on 2026-07-16 (commit [`c1fc59c`](https://github.com/castorini/anserini/commit/c1fc59ca973eb3dab0126cdb5d08fded64869431))
+ Results reproduced by [@carlosp2001](https://github.com/carlosp2001) on 2026-07-18 (commit [`92f0bba`](https://github.com/castorini/anserini/commit/92f0bbac97ac1a658f9be2d02124a543c0b134e3))
+ Results reproduced by [@mihiit](https://github.com/mihiit) on 2026-07-23 (commit [`45118b9`](https://github.com/castorini/anserini/commit/45118b90c8bc90c31cddc2b206f8cd59f2d497d1))
+ Results reproduced by [@BakaryGibba](https://github.com/BakaryGibba) on 2026-07-27 (commit [`45118b9`](https://github.com/castorini/anserini/commit/45118b90c8bc90c31cddc2b206f8cd59f2d497d1))
+ Results reproduced by [@niloy-biswas](https://github.com/niloy-biswas) on 2026-07-30 (commit [`02f25de`](https://github.com/castorini/anserini/commit/02f25dea042ee651085340d60ffbe9bc9820169b))
+ Results reproduced by [@dawoodkhandev](https://github.com/dawoodkhandev) on 2026-08-02 (commit [`ff848cb`](https://github.com/castorini/anserini/commit/ff848cb5872b42ee5305dbb1e27d72d2602aeade))
+ Results reproduced by [@Hamza-Nadif](https://github.com/Hamza-Nadif) on 2026-08-03 (commit [`3a52e64`](https://github.com/castorini/anserini/commit/3a52e64fa331ade3de312b47b3674117aad399c4))
+ Results reproduced by [@mahimairaja](https://github.com/mahimairaja) on 2026-08-04 (commit [`92303d1`](https://github.com/castorini/anserini/commit/92303d179329740fd67d17983fdea69d3f18f6d8))
+ Results reproduced by [@nomsou](https://github.com/nomsou) on 2026-08-07 (commit [`1272378`](https://github.com/castorini/anserini/commit/127237835c675272668f0d65420602117fe50d09))
+ Results reproduced by [@Navid-Ebadi-2003](https://github.com/Navid-Ebadi-2003) on 2026-08-09 (commit [`b99e095`](https://github.com/castorini/anserini/commit/b99e09582d3c3880c87e43eb0e1040adb4cfa0ac))
+ Results reproduced by [@akshaldhal](https://github.com/akshaldhal) on 2026-08-10 (commit [`b99e095`](https://github.com/castorini/anserini/commit/b99e09582d3c3880c87e43eb0e1040adb4cfa0ac))
+ Results reproduced by [@mehra-es](https://github.com/mehra-es) on 2026-08-11 (commit [`4179733`](https://github.com/castorini/anserini/commit/4179733cc8aabefd22a7cb1f3e674cbc347a3953))
+ Results reproduced by [@Rex-fortune](https://github.com/Rex-fortune) on 2026-08-12 (commit [`b99e095`](https://github.com/castorini/anserini/commit/b99e09582d3c3880c87e43eb0e1040adb4cfa0ac))
+ Results reproduced by [@Evan-Lowry](https://github.com/Evan-Lowry) on 2026-08-13 (commit [`ff848cb`](https://github.com/castorini/anserini/commit/ff848cb5872b42ee5305dbb1e27d72d2602aeade))
+ Results reproduced by [@AhmadT198](https://github.com/AhmadT198) on 2026-08-15 (commit [`9bfc04b`](https://github.com/castorini/anserini/commit/9bfc04b2d5f22e3acf56edf43d06c1efa5fe2783))
+ Results reproduced by [@taherb22](https://github.com/taherb22) on 2026-08-16 (commit [`9bfc04b`](https://github.com/castorini/anserini/commit/9bfc04b2d5f22e3acf56edf43d06c1efa5fe2783))
+ Results reproduced by [@datascientist970](https://github.com/datascientist970) on 2026-08-17 (commit [`9bfc04b`](https://github.com/castorini/anserini/commit/9bfc04b2d5f22e3acf56edf43d06c1efa5fe2783))
+ Results reproduced by [@sattipraveena3-sudo](https://github.com/sattipraveena3-sudo) on 2026-08-21 (commit [`d02b3dd`](https://github.com/castorini/anserini/commit/d02b3dd3c85c81a675c4f5a7dc721ab249170817))
+ Results reproduced by [@agnesoyedokun](https://github.com/agnesoyedokun) on 2026-08-22 (commit [`81e3414`](https://github.com/castorini/anserini/commit/81e3414573a39ad7433d271c5cadc360bc821945))
+ Results reproduced by [@Ali-Sherazii](https://github.com/Ali-Sherazii) on 2026-08-25 (commit [`efb96dd`](https://github.com/castorini/anserini/commit/efb96ddf50857058c68298efb4a5430d1af1f95e))
+ Results reproduced by [@seangebob](https://github.com/seangebob) on 2026-08-26 (commit [`d178a77`](https://github.com/castorini/anserini/commit/d178a7748b5b25b7c9238df6cb1eac134e2e6b58))
+ Results reproduced by [@nointro3493](https://github.com/nointro3493) on 2026-08-29 (commit [`843af42`](https://github.com/castorini/anserini/commit/843af42914a62542053a5519ea92a1fc55f0ec0a))
+ Results reproduced by [@iwis19](https://github.com/iwis19) on 2026-08-29 (commit [`b228451`](https://github.com/castorini/anserini/commit/b228451f07ac86a59b3b93d35287e36a4c69fb4b))
+ Results reproduced by [@sliverdancer](https://github.com/sliverdancer) on 2026-08-29 (commit [`d178a77`](https://github.com/castorini/anserini/commit/d178a7748b5b25b7c9238df6cb1eac134e2e6b58))
+ Results reproduced by [@Ben-geo](https://github.com/Ben-geo) on 2026-08-31 (commit [`b228451`](https://github.com/castorini/anserini/commit/b228451f07ac86a59b3b93d35287e36a4c69fb4b))
+ Results reproduced by [@jnx01](https://github.com/jnx01) on 2026-08-31 (commit [`b228451`](https://github.com/castorini/anserini/commit/b228451f07ac86a59b3b93d35287e36a4c69fb4b))
+ Results reproduced by [@ParsaA2006](https://github.com/ParsaA2006) on 2026-09-04 (commit [`8af8d25`](https://github.com/castorini/anserini/commit/8af8d25810cdacf2a1f5d41c4a75f578bc4f96a9))
+ Results reproduced by [@mentaltraffic](https://github.com/mentaltraffic) on 2026-09-05 (commit [`8af8d25`](https://github.com/castorini/anserini/commit/8af8d25810cdacf2a1f5d41c4a75f578bc4f96a9))
+ Results reproduced by [@kamrankhoxa](https://github.com/kamrankhoxa) on 2026-09-07 (commit [`30e0b11`](https://github.com/castorini/anserini/commit/30e0b113a5bbc5e4d5b7d573ee9ed5c903e6a204))
+ Results reproduced by [@zhouwinston1](https://github.com/zhouwinston1) on 2026-09-08 (commit [`30e0b11`](https://github.com/castorini/anserini/commit/30e0b113a5bbc5e4d5b7d573ee9ed5c903e6a204))
+ Results reproduced by [@tanvirsarao](https://github.com/tanvirsarao) on 2026-09-09 (commit [`6c25df5`](https://github.com/castorini/anserini/commit/6c25df51724f3afc75b0daf8791ec5c79975efbe))
+ Results reproduced by [@ahmadsiddiqui25](https://github.com/ahmadsiddiqui25) on 2026-09-13 (commit [`5821717`](https://github.com/castorini/anserini/commit/58217175b415efb953fdf5d7e84d3773ae09f966))
+ Results reproduced by [@Kiarash-Ghaderi](https://github.com/Kiarash-Ghaderi) on 2026-09-13 (commit [`5821717`](https://github.com/castorini/anserini/commit/58217175b415efb953fdf5d7e84d3773ae09f966))
+ Results reproduced by [@Pasindu-Madhuwantha](https://github.com/Pasindu-Madhuwantha) on 2026-09-13 (commit [`5821717`](https://github.com/castorini/anserini/commit/58217175b415efb953fdf5d7e84d3773ae09f966))
+ Results reproduced by [@ivan2001kkk](https://github.com/ivan2001kkk) on 2026-09-13 (commit [`47370a7`](https://github.com/castorini/anserini/commit/47370a7d94db8fea804b9269243a1559c6e1015c))
+ Results reproduced by [@Ajay9450](https://github.com/Ajay9450) on 2026-09-14 (commit [`5821717`](https://github.com/castorini/anserini/commit/58217175b415efb953fdf5d7e84d3773ae09f966))
+ Results reproduced by [@nimra-maqbool](https://github.com/nimra-maqbool) on 2026-09-15 (commit [`5821717`](https://github.com/castorini/anserini/commit/58217175b415efb953fdf5d7e84d3773ae09f966))
+ Results reproduced by [@Juliahoyyy](https://github.com/Juliahoyyy) on 2026-09-15 (commit [`ad5a11c`](https://github.com/castorini/anserini/commit/ad5a11c6eb403102cf3b7213a824d9a114162c80))
+ Results reproduced by [@zahid111777](https://github.com/zahid111777) on 2026-09-16 (commit [`47370a7`](https://github.com/castorini/anserini/commit/47370a7d94db8fea804b9269243a1559c6e1015c))
+ Results reproduced by [@WahajAli14](https://github.com/WahajAli14) on 2026-09-18 (commit [`ace2729`](https://github.com/castorini/anserini/commit/ace27299f7bf094b3e231c75ebf72ff5fe583e81))
+ Results reproduced by [@Daveed-shee](https://github.com/Daveed-shee) on 2026-09-18 (commit [`47370a7`](https://github.com/castorini/anserini/commit/47370a7d94db8fea804b9269243a1559c6e1015c))
+ Results reproduced by [@Ehren-Chuah](https://github.com/Ehren-Chuah) on 2026-09-19 (commit [`ace2729`](https://github.com/castorini/anserini/commit/ace27299f7bf094b3e231c75ebf72ff5fe583e81))
+ Results reproduced by [@Firdovsirz](https://github.com/Firdovsirz) on 2026-09-20 (commit [`571320d`](https://github.com/castorini/anserini/commit/571320dda63d7a0a97f3da87c7933695a6631f47))
+ Results reproduced by [@bmqube](https://github.com/bmqube) on 2026-09-22 (commit [`e252db4`](https://github.com/castorini/anserini/commit/e252db42559b6a3bfdc39c3a4c305b95c8615caa))
+ Results reproduced by [@AmirhosseinGhobakhloo](https://github.com/AmirhosseinGhobakhloo) on 2026-09-22 (commit [`47370a7`](https://github.com/castorini/anserini/commit/47370a7d94db8fea804b9269243a1559c6e1015c))
+ Results reproduced by [@mankydanky](https://github.com/mankydanky) on 2026-09-25 (commit [`2e00750`](https://github.com/castorini/anserini/commit/2e0075080dc5cc610131b7b78a972e2da8974c83))
+ Results reproduced by [@nabirarashid](https://github.com/nabirarashid) on 2026-09-26 (commit [`2e00750`](https://github.com/castorini/anserini/commit/2e0075080dc5cc610131b7b78a972e2da8974c83))
+ Results reproduced by [@UmmayMaimonaChaman](https://github.com/UmmayMaimonaChaman) on 2026-09-28 (commit [`d1b8025`](https://github.com/castorini/anserini/commit/d1b80256f4bb0a59d1d6b9a91592e5d9701240dc))
+ Results reproduced by [@GavinYou4](https://github.com/GavinYou4) on 2026-09-28 (commit [`6c72234`](https://github.com/castorini/anserini/commit/6c722342554dabe5999a4634dbf906105f247dcf))
+ Results reproduced by [@ifeanyidike](https://github.com/ifeanyidike) on 2026-10-02 (commit [`ea4a234`](https://github.com/castorini/anserini/commit/ea4a234303b029eefae71385c031cd34af167a2b))
+ Results reproduced by [@rs105](https://github.com/rs105) on 2026-10-03 (commit [`ea4a234`](https://github.com/castorini/anserini/commit/ea4a234303b029eefae71385c031cd34af167a2b))
+ Results reproduced by [@HasanMahmudShanto](https://github.com/HasanMahmudShanto) on 2026-10-03 (commit [`6c72234`](https://github.com/castorini/anserini/commit/6c722342554dabe5999a4634dbf906105f247dcf))
+ Results reproduced by [@BingjieQian-cs](https://github.com/BingjieQian-cs) on 2026-10-04 (commit [`ea4a234`](https://github.com/castorini/anserini/commit/ea4a234303b029eefae71385c031cd34af167a2b))
+ Results reproduced by [@isogand](https://github.com/isogand) on 2026-10-04 (commit [`90cfc1e`](https://github.com/castorini/anserini/commit/90cfc1ec7abf3cb5bb7a9cc43dfec554c2204443))
+ Results reproduced by [@htanugarapur](https://github.com/htanugarapur) on 2026-10-04 (commit [`ea4a234`](https://github.com/castorini/anserini/commit/ea4a234303b029eefae71385c031cd34af167a2b))
+ Results reproduced by [@gauraang01](https://github.com/gauraang01) on 2026-10-05 (commit [`ea4a234`](https://github.com/castorini/anserini/commit/ea4a234303b029eefae71385c031cd34af167a2b))
+ Results reproduced by [@aidanyee17](https://github.com/aidanyee17) on 2026-10-06 (commit [`ea4a234`](https://github.com/castorini/anserini/commit/ea4a234303b029eefae71385c031cd34af167a2b))
+ Results reproduced by [@utkarshg20](https://github.com/utkarshg20) on 2026-10-07 (commit [`900386b`](https://github.com/castorini/anserini/commit/900386b173e82c5fc5940973624bf7ab64d74559))
+ Results reproduced by [@cryptic0053](https://github.com/cryptic0053) on 2026-10-07 (commit [`ea4a234`](https://github.com/castorini/anserini/commit/ea4a234303b029eefae71385c031cd34af167a2b))
+ Results reproduced by [@Chen1919](https://github.com/Chen1919) on 2026-10-08 (commit [`59cb75f`](https://github.com/castorini/anserini/commit/59cb75fe30582186a233b0613cdf9dab6b7b364d))
+ Results reproduced by [@james-yu2005](https://github.com/james-yu2005) on 2026-10-08 (commit [`6442451`](https://github.com/castorini/anserini/commit/64424514acdbcf17b6ef09f48d4750a4d8cf414b))
+ Results reproduced by [@Fuad-Rafi](https://github.com/Fuad-Rafi) on 2026-10-09 (commit [`578143e`](https://github.com/castorini/anserini/commit/578143efbb73d842748e6a3c379f40f459d03895))
+ Results reproduced by [@Jaasia25](https://github.com/Jaasia25) on 2026-10-10 (commit [`ea4a234`](https://github.com/castorini/anserini/commit/ea4a234303b029eefae71385c031cd34af167a2b))
+ Results reproduced by [@anabansal](https://github.com/anabansal) on 2026-10-10 (commit [`491d1a2`](https://github.com/castorini/anserini/commit/491d1a2b42e3938d38b789dfd1360deb76ab58d0))
+ Results reproduced by [@nathyBekele](https://github.com/nathyBekele) on 2026-10-10 (commit [`491d1a2`](https://github.com/castorini/anserini/commit/491d1a2b42e3938d38b789dfd1360deb76ab58d0))
+ Results reproduced by [@rasyosef](https://github.com/rasyosef) on 2026-10-11 (commit [`1e8099f`](https://github.com/castorini/anserini/commit/1e8099fcd460aefd09c4006bd66c1063e17d32d9))
+ Results reproduced by [@capemox](https://github.com/capemox) on 2026-10-12 (commit [`1e8099f`](https://github.com/castorini/anserini/commit/1e8099fcd460aefd09c4006bd66c1063e17d32d9))
+ Results reproduced by [@GuranshSinghKohli](https://github.com/GuranshSinghKohli) on 2026-10-15 (commit [`d033ef1`](https://github.com/castorini/anserini/commit/d033ef197035bda1723e67b1bca8936b9a821139))
+ Results reproduced by [@Ninjacat10](https://github.com/Ninjacat10) on 2026-10-16 (commit [`0387a59`](https://github.com/castorini/anserini/commit/0387a5978c029ed1928eb642278faeb03296d86c))
+ Results reproduced by [@Kannav02](https://github.com/Kannav02) on 2026-10-16 (commit [`0387a59`](https://github.com/castorini/anserini/commit/0387a5978c029ed1928eb642278faeb03296d86c))
+ Results reproduced by [@natty6418](https://github.com/natty6418) on 2026-10-16 (commit [`d033ef1`](https://github.com/castorini/anserini/commit/d033ef197035bda1723e67b1bca8936b9a821139))
+ Results reproduced by [@somanshudev](https://github.com/somanshudev) on 2026-10-18 (commit [`d033ef1`](https://github.com/castorini/anserini/commit/d033ef197035bda1723e67b1bca8936b9a821139))
+ Results reproduced by [@mahmoudfarhat13](https://github.com/mahmoudfarhat13) on 2026-10-19 (commit [`c4c2666`](https://github.com/castorini/anserini/commit/c4c26663e0ae273acf9a7b2e91986e7e005286ec))
+ Results reproduced by [@msghik](https://github.com/msghik) on 2026-10-19 (commit [`c4c2666`](https://github.com/castorini/anserini/commit/c4c26663e0ae273acf9a7b2e91986e7e005286ec))
+ Results reproduced by [@garvitkaushik-123](https://github.com/garvitkaushik-123) on 2026-10-20 (commit [`79bd2f2`](https://github.com/castorini/anserini/commit/79bd2f2e24ce1f0f0e2e505e7816b6368cc5119c))
+ Results reproduced by [@paudelanil](https://github.com/paudelanil) on 2026-10-20 (commit [`79bd2f2`](https://github.com/castorini/anserini/commit/79bd2f2e24ce1f0f0e2e505e7816b6368cc5119c))
+ Results reproduced by [@saadbinather](https://github.com/saadbinather) on 2026-10-20 (commit [`4200762`](https://github.com/castorini/anserini/commit/420076273e8633dc7971c7ba4efce68d16f9381d))
+ Results reproduced by [@Jamal-Ahmed-Khan](https://github.com/Jamal-Ahmed-Khan) on 2026-10-23 (commit [`6778bb7`](https://github.com/castorini/anserini/commit/6778bb7fe36a406be2173e6d1c12cadabc32651a))
+ Results reproduced by [@moghazym](https://github.com/moghazym) on 2026-10-24 (commit [`900386b`](https://github.com/castorini/anserini/commit/900386b173e82c5fc5940973624bf7ab64d74559))
+ Results reproduced by [@AliMohammadiiii](https://github.com/AliMohammadiiii) on 2026-10-24 (commit [`59d6fa7`](https://github.com/castorini/anserini/commit/59d6fa720ffdf2af7f68e453ca97fa5b452289bf))
+ Results reproduced by [@StephenRebel](https://github.com/StephenRebel) on 2026-10-26 (commit [`5877aed`](https://github.com/castorini/anserini/commit/5877aedfc1a4781bbe6263f9853f2ad66d6fa2b2))
+ Results reproduced by [@orangepineapple](https://github.com/orangepineapple) on 2026-10-27 (commit [`5877aedf`](https://github.com/castorini/anserini/commit/5877aedfc1a4781bbe6263f9853f2ad66d6fa2b2))
+ Results reproduced by [@AwwalMudashir](https://github.com/AwwalMudashir) on 2026-10-27 (commit [`a318eef`](https://github.com/castorini/anserini/commit/a318eef46d2141b71f1795a8ae9ca96f26ea9175))
+ Results reproduced by [@bardia1122](https://github.com/bardia1122) on 2026-10-28 (commit [`7ec35df`](https://github.com/castorini/anserini/commit/7ec35df889c8d12072652cea8df7cf877b9c5340))
+ Results reproduced by [@junieberry](https://github.com/junieberry) on 2026-10-30 (commit [`c0dcb02`](https://github.com/castorini/anserini/commit/c0dcb02732f5bf2725f2ee8a10f2efdc016feed5))
+ Results reproduced by [@pawansapkota100](https://github.com/pawansapkota100) on 2026-10-31 (commit [`8bf7d5e`](https://github.com/castorini/anserini/commit/8bf7d5e0a1a12ce4b6baaa0606e5b2e1eba4ac67))
+ Results reproduced by [@marwa-kiani17](https://github.com/marwa-kiani17) on 2026-11-02 (commit [`aa3930f`](https://github.com/castorini/anserini/commit/aa3930fedb57c00b4c92ba70589a5c9e5beeac4b))
+ Results reproduced by [@nothingdev32](https://github.com/nothingdev32) on 2026-11-03 (commit [`7c796ff`](https://github.com/castorini/anserini/commit/7c796ffcdcfe178943472a0de769c324e45de293))
+ Results reproduced by [@karanverma](https://github.com/karanverma) on 2026-11-04 (commit [`e920b4a`](https://github.com/castorini/anserini/commit/e920b4ad3621da7b61ba81ac9251842dfb1d6f07))
+ Results reproduced by [@fakhirhassan](https://github.com/fakhirhassan) on 2026-11-05 (commit [`37274e3`](https://github.com/castorini/anserini/commit/37274e31df3e86cd300a4188fc95d369c64efe29))
+ Results reproduced by [@oma452](https://github.com/oma452) on 2026-11-06 (commit [`aa3930f`](https://github.com/castorini/anserini/commit/aa3930fedb57c00b4c92ba70589a5c9e5beeac4b))
+ Results reproduced by [@Md7tz](https://github.com/Md7tz) on 2026-11-07 (commit [`92f8cb9`](https://github.com/castorini/anserini/commit/92f8cb98ec54ce891f507dc01b22247eae34127b))
+ Results reproduced by [@rabiyasalehjee](https://github.com/rabiyasalehjee) on 2026-11-07 (commit [`e920b4a`](https://github.com/castorini/anserini/commit/e920b4ad3621da7b61ba81ac9251842dfb1d6f07))
+ Results reproduced by [@vardah-ch](https://github.com/vardah-ch) on 2026-11-08 (commit [`92f8cb9`](https://github.com/castorini/anserini/commit/92f8cb98ec54ce891f507dc01b22247eae34127b))
+ Results reproduced by [@ghaus-malik](https://github.com/ghaus-malik) on 2026-11-08 (commit [`80319f4`](https://github.com/castorini/anserini/commit/80319f4088fbb04ab40e80b5fe3a883038ad6994))
+ Results reproduced by [@mrnabdulai](https://github.com/mrnabdulai) on 2026-11-09 (commit [`92f8cb9`](https://github.com/castorini/anserini/commit/92f8cb98ec54ce891f507dc01b22247eae34127b))
+ Results reproduced by [@afroza-akter-cuet](https://github.com/afroza-akter-cuet) on 2026-11-10 (commit [`44c9ce9`](https://github.com/castorini/anserini/commit/44c9ce9e4548703db69f3a7df04b2297c32bbd5f))
+ Results reproduced by [@nahid2003131](https://github.com/nahid2003131) on 2026-11-11 (commit [`44c9ce9`](https://github.com/castorini/anserini/commit/44c9ce9e4548703db69f3a7df04b2297c32bbd5f))
+ Results reproduced by [@MuhammadBilalKhan267](https://github.com/MuhammadBilalKhan267) on 2026-11-11 (commit [`6390709`](https://github.com/castorini/anserini/commit/6390709ad7a637ec974b69d8a8556e9607652edc))
+ Results reproduced by [@sayyedwajih](https://github.com/sayyedwajih) on 2026-11-11 (commit [`6f5a922`](https://github.com/castorini/anserini/commit/6f5a922c7a8361d63a7a78b37c4921743a7c57c8))
+ Results reproduced by [@musaarfah](https://github.com/musaarfah) on 2026-11-12 (commit [`44c9ce9`](https://github.com/castorini/anserini/commit/44c9ce9e4548703db69f3a7df04b2297c32bbd5f))
+ Results reproduced by [@stallionn](https://github.com/stallionn) on 2026-11-13 (commit [`d69c77b`](https://github.com/castorini/anserini/commit/d69c77b43a5eb59a7e735b1b3a5438de8e14e567))
+ Results reproduced by [@capnmav77](https://github.com/capnmav77) on 2026-11-13 (commit [`d69c77b`](https://github.com/castorini/anserini/commit/d69c77b43a5eb59a7e735b1b3a5438de8e14e567))
+ Results reproduced by [@MohammadAmanlou](https://github.com/MohammadAmanlou) on 2026-11-14 (commit [`6f47d1f`](https://github.com/castorini/anserini/commit/6f47d1ff3d019915beb9ef731e24dcb2889eef92))
+ Results reproduced by [@AmirAshkanChavoshi](https://github.com/AmirAshkanChavoshi) on 2026-11-15 (commit [`7ec35df`](https://github.com/castorini/anserini/commit/7ec35df889c8d12072652cea8df7cf877b9c5340))
+ Results reproduced by [@pa06lak](https://github.com/pa06lak) on 2026-11-16 (commit [`7b08f29`](https://github.com/castorini/anserini/commit/7b08f2954d8390a85370e68ab3a3ff8164f7dd0b))
+ Results reproduced by [@s4natk](https://github.com/s4natk) on 2026-11-17 (commit [`740e7b8`](https://github.com/castorini/anserini/commit/740e7b84e3c1a3172158c4c920505d7637449d03))
+ Results reproduced by [@UsmanGhias](https://github.com/UsmanGhias) on 2026-11-17 (commit [`f69dc1b`](https://github.com/castorini/anserini/commit/f69dc1bf7ecfc2b8fcfccd364f39788bf125419d))
+ Results reproduced by [@sjyoo88](https://github.com/sjyoo88) on 2026-11-18 (commit [`f6eae4b`](https://github.com/castorini/anserini/commit/f6eae4b92ab53dcc4f4de5f418e0010bc2703cd7))
+ Results reproduced by [@MasihMoafi](https://github.com/MasihMoafi) on 2026-11-18 (commit [`7b08f29`](https://github.com/castorini/anserini/commit/7b08f2954d8390a85370e68ab3a3ff8164f7dd0b))
+ Results reproduced by [@Aviciiiiii](https://github.com/Aviciiiiii) on 2026-11-19 (commit [`d69c77b`](https://github.com/castorini/anserini/commit/d69c77b43a5eb59a7e735b1b3a5438de8e14e567))
+ Results reproduced by [@dlim2011](https://github.com/dlim2011) on 2026-11-22 (commit [`f69dc1b`](https://github.com/castorini/anserini/commit/f69dc1bf7ecfc2b8fcfccd364f39788bf125419d))
+ Results reproduced by [@Harsh23Kashyap](https://github.com/Harsh23Kashyap) on 2026-11-23 (commit [`74596da`](https://github.com/castorini/anserini/commit/74596dac2b5f69db2c1eb20374949efea19fe274))
+ Results reproduced by [@AASani29](https://github.com/AASani29) on 2026-11-24 (commit [`74596da`](https://github.com/castorini/anserini/commit/74596dac2b5f69db2c1eb20374949efea19fe274))
+ Results reproduced by [@jainary4](https://github.com/jainary4) on 2026-11-25 (commit [`92b9d60`](https://github.com/castorini/anserini/commit/92b9d604b05e7685d341ce1d755becf8a8cd03ae))
+ Results reproduced by [@Anushagarg25](https://github.com/Anushagarg25) on 2026-11-28 (commit [`c8d0768`](https://github.com/castorini/anserini/commit/c8d0768c663cf013708c14a41bd617e27ee20f4a))
+ Results reproduced by [@prayaagm](https://github.com/prayaagm) on 2026-11-28 (commit [`6778bb7`](https://github.com/castorini/anserini/commit/6778bb7fe36a406be2173e6d1c12cadabc32651a))
+ Results reproduced by [@Ashish200528](https://github.com/Ashish200528) on 2026-11-29 (commit [`8854e27`](https://github.com/castorini/anserini/commit/8854e27caad0651d06352381832921b06c0016bb))
+ Results reproduced by [@kmalawany](https://github.com/kmalawany) on 2026-11-29 (commit [`8963971`](https://github.com/castorini/anserini/commit/89639716f29515ea8470ca26bfe0ea6687880fa3))
+ Results reproduced by [@prabhgunbhatia](https://github.com/prabhgunbhatia) on 2026-11-30 (commit [`95c5c3c`](https://github.com/castorini/anserini/commit/95c5c3c4869645fb3f5c152d0b1004367b814b2b))
+ Results reproduced by [@EithanY-Coder](https://github.com/EithanY-Coder) on 2026-12-04 (commit [`95c5c3c`](https://github.com/castorini/anserini/commit/95c5c3c4869645fb3f5c152d0b1004367b814b2b))
+ Results reproduced by [@defAaron](https://github.com/defAaron) on 2026-12-04 (commit [`3cf4a31`](https://github.com/castorini/anserini/commit/3cf4a31b00c811ccfbd4f731983a749479de8aa9))
+ Results reproduced by [@haaaarsh4](https://github.com/haaaarsh4) on 2026-12-05 (commit [`e7449b9`](https://github.com/castorini/anserini/commit/e7449b9b329318a0ed6b306c03b8daf2821127d4))
+ Results reproduced by [@evil-des](https://github.com/evil-des) on 2026-12-06 (commit [`7b08f29`](https://github.com/castorini/anserini/commit/7b08f2954d8390a85370e68ab3a3ff8164f7dd0b))
+ Results reproduced by [@allannyang](https://github.com/allannyang) on 2026-12-06 (commit [`9d38658`](https://github.com/castorini/anserini/commit/9d38658523aca869c84c2fe4672fcedb12cacbef))
+ Results reproduced by [@ErfanMohammdpour](https://github.com/ErfanMohammdpour) on 2026-12-08 (commit [`6cf0fdc`](https://github.com/castorini/anserini/commit/6cf0fdc42f28ad9630613d1af2ab9fe166c232b1))
+ Results reproduced by [@phl-blu](https://github.com/phl-blu) on 2026-12-10 (commit [`0a402ae`](https://github.com/castorini/anserini/commit/0a402ae611659587652da53a7146eb4d3cd21e29))
+ Results reproduced by [@Dgupta3321](https://github.com/Dgupta3321) on 2026-12-12 (commit [`0a402ae`](https://github.com/castorini/anserini/commit/0a402ae611659587652da53a7146eb4d3cd21e29))
+ Results reproduced by [@parsa-ghofrani](https://github.com/parsa-ghofrani) on 2026-12-12 (commit [`aa6ed22`](https://github.com/castorini/anserini/commit/aa6ed2224a17cd8887a88af6d213efeec6af5866))
+ Results reproduced by [@anirudhlakhotia](https://github.com/anirudhlakhotia) on 2026-12-16 (commit [`1cde1f8`](https://github.com/castorini/anserini/commit/1cde1f8a8d36e32a900efc1f267eebad1fb79e77))
+ Results reproduced by [@wadhwashivam](https://github.com/wadhwashivam) on 2026-12-17 (commit [`d5ef4b8`](https://github.com/castorini/anserini/commit/d5ef4b80c5a481e45bef0801fedca6e4af5550bb))
+ Results reproduced by [@samkaypro](https://github.com/samkaypro) on 2026-12-18 (commit [`fb81c9e`](https://github.com/castorini/anserini/commit/fb81c9e855d2120e846465c5ced70a2af83894f8))
+ Results reproduced by [@pooriyasafaei](https://github.com/pooriyasafaei) on 2026-12-18 (commit [`5aca3c2`](https://github.com/castorini/anserini/commit/5aca3c20074f0b8c09e07fa4e802dabc104011f5))
+ Results reproduced by [@RxWhizz](https://github.com/RxWhizz) on 2026-12-19 (commit [`5aca3c2`](https://github.com/castorini/anserini/commit/5aca3c20074f0b8c09e07fa4e802dabc104011f5))
+ Results reproduced by [@hasannaveed](https://github.com/hasannaveed) on 2026-12-21 (commit [`5aca3c2`](https://github.com/castorini/anserini/commit/5aca3c20074f0b8c09e07fa4e802dabc104011f5))
+ Results reproduced by [@Barbod1380](https://github.com/Barbod1380) on 2026-12-23 (commit [`b274fa2`](https://github.com/castorini/anserini/commit/b274fa279a7a0c2e7083ec2e213953cbda56675a))
+ Results reproduced by [@aboodsalman](https://github.com/aboodsalman) on 2026-12-24 (commit [`b274fa2`](https://github.com/castorini/anserini/commit/b274fa279a7a0c2e7083ec2e213953cbda56675a))
+ Results reproduced by [@nir1r7](https://github.com/nir1r7) on 2026-12-24 (commit [`b274fa2`](https://github.com/castorini/anserini/commit/b274fa279a7a0c2e7083ec2e213953cbda56675a))
+ Results reproduced by [@hosein-fanai](https://github.com/hosein-fanai) on 2026-12-24 (commit [`b274fa2`](https://github.com/castorini/anserini/commit/b274fa279a7a0c2e7083ec2e213953cbda56675a))
+ Results reproduced by [@Med-NCoding](https://github.com/Med-NCoding) on 2026-12-25 (commit [`b274fa2`](https://github.com/castorini/anserini/commit/b274fa279a7a0c2e7083ec2e213953cbda56675a))
+ Results reproduced by [@JB-Cole](https://github.com/JB-Cole) on 2026-12-28 (commit [`938d23d`](https://github.com/castorini/anserini/commit/938d23dc56bf2defc1e2a4cd5d3464f5025c11de))
+ Results reproduced by [@David-mXu](https://github.com/David-mXu) on 2026-12-28 (commit [`b274fa2`](https://github.com/castorini/anserini/commit/b274fa279a7a0c2e7083ec2e213953cbda56675a))
+ Results reproduced by [@kaiyaok2](https://github.com/kaiyaok2) on 2026-12-28 (commit [`87aafe3`](https://github.com/castorini/anserini/commit/87aafe375c0b2158a626fe6a0865a285834ed5f9))
+ Results reproduced by [@amitkuma-1234](https://github.com/amitkuma-1234) on 2026-12-30 (commit [`2e300bd`](https://github.com/castorini/anserini/commit/2e300bdb74e8fced2aff742a82620184a9270c02))
+ Results reproduced by [@ahmedalashii](https://github.com/ahmedalashii) on 2026-12-31 (commit [`c9ac8bf`](https://github.com/castorini/anserini/commit/c9ac8bf3f2ceb39f8a56cfe9684910e37613be82))
