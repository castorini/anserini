# <img src="../../anserini-logo.png" height="30" /> QA on Wikipedia 100-word splits

**Anserini reproductions from document collection**

+ **Models**: BM25
+ **Config**: [`wikipedia-dpr-100w-bm25.yaml`](../../../src/main/resources/reproduce/from-document-collection/configs/wikipedia-dpr-100w-bm25.yaml)
+ **Template**: [`wikipedia-dpr-100w-bm25.template`](../../../src/main/resources/reproduce/from-document-collection/docgen/wikipedia-dpr-100w-bm25.template)

This page documents QA regression experiments on the `wikipedia-dpr-100w` corpus, which is integrated into Anserini's reproduction testing framework.

This page is automatically generated from [this template](../../../src/main/resources/reproduce/from-document-collection/docgen/wikipedia-dpr-100w-bm25.template) by the `GenerateReproductionDocsFromDocumentCollectionTest` JUnit test case, so do not modify this page directly; modify the template instead.

From one of our Waterloo servers (e.g., `orca`), the following command will perform the complete reproduction, end to end:

```bash
bin/run.sh io.anserini.reproduce.ReproduceFromDocumentCollection --index --verify --search --config wikipedia-dpr-100w-bm25
```

## Indexing

Typical indexing command:

```bash
bin/run.sh io.anserini.index.IndexCollection \
  -threads 8 \
  -collection JsonCollection \
  -input /path/to/wikipedia-dpr-100w \
  -generator DefaultLuceneDocumentGenerator \
  -index indexes/lucene-inverted.wikipedia-dpr-100w/ \
  -storeRaw \
  >& logs/log.wikipedia-dpr-100w &
```

The directory `/path/to/wikipedia-dpr-100w/`should be a directory containing the wikipedia-dpr-100w passages collection retrieved from [here](https://dl.fbaipublicfiles.com/dpr/wikipedia_split/psgs_w100.tsv.gz).

For additional details, see explanation of [common indexing options](../../common-indexing-options.md).

## Retrieval

Topics and qrels are stored in a [centralized repo containing evaluation data](https://github.com/castorini/eval).
The regression experiments here evaluate on the test sets of Natural Questions, TriviaQA, SQuAD, and WebQuestions.

After indexing has completed, you should be able to perform retrieval as follows:

```bash
bin/run.sh io.anserini.search.SearchCollection \
  -index indexes/lucene-inverted.wikipedia-dpr-100w/ \
  -topics dpr.nq.test \
  -topicReader DprJsonl \
  -output runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.nq.test.txt \
  -bm25 -hits 100 &
bin/run.sh io.anserini.search.SearchCollection \
  -index indexes/lucene-inverted.wikipedia-dpr-100w/ \
  -topics dpr.trivia.test \
  -topicReader DprJsonl \
  -output runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.trivia.test.txt \
  -bm25 -hits 100 &
bin/run.sh io.anserini.search.SearchCollection \
  -index indexes/lucene-inverted.wikipedia-dpr-100w/ \
  -topics dpr.squad.test \
  -topicReader DprJsonl \
  -output runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.squad.test.txt \
  -bm25 -hits 100 &
bin/run.sh io.anserini.search.SearchCollection \
  -index indexes/lucene-inverted.wikipedia-dpr-100w/ \
  -topics dpr.wq.test \
  -topicReader DprJsonl \
  -output runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.wq.test.txt \
  -bm25 -hits 100 &
bin/run.sh io.anserini.search.SearchCollection \
  -index indexes/lucene-inverted.wikipedia-dpr-100w/ \
  -topics dpr.curated.test \
  -topicReader DprJsonl \
  -output runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.curated.test.txt \
  -bm25 -hits 100 &
bin/run.sh io.anserini.search.SearchCollection \
  -index indexes/lucene-inverted.wikipedia-dpr-100w/ \
  -topics nq.test \
  -topicReader DprJsonl \
  -output runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-nq.test.txt \
  -bm25 -hits 100 &
```

Evaluation can be performed using `trec_eval`:

```bash
bin/trec_eval -c -m success.20 wikipedia-dpr-100w.bm25top100.dpr.nq.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.nq.test.txt
bin/trec_eval -c -m success.100 wikipedia-dpr-100w.bm25top100.dpr.nq.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.nq.test.txt
bin/trec_eval -c -m success.20 wikipedia-dpr-100w.bm25top100.dpr.trivia.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.trivia.test.txt
bin/trec_eval -c -m success.100 wikipedia-dpr-100w.bm25top100.dpr.trivia.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.trivia.test.txt
bin/trec_eval -c -m success.20 wikipedia-dpr-100w.bm25top100.dpr.squad.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.squad.test.txt
bin/trec_eval -c -m success.100 wikipedia-dpr-100w.bm25top100.dpr.squad.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.squad.test.txt
bin/trec_eval -c -m success.20 wikipedia-dpr-100w.bm25top100.dpr.wq.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.wq.test.txt
bin/trec_eval -c -m success.100 wikipedia-dpr-100w.bm25top100.dpr.wq.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.wq.test.txt
bin/trec_eval -c -m success.20 wikipedia-dpr-100w.bm25top100.dpr.curated.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.curated.test.txt
bin/trec_eval -c -m success.100 wikipedia-dpr-100w.bm25top100.dpr.curated.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-dpr.curated.test.txt
bin/trec_eval -c -m success.20 wikipedia-dpr-100w.bm25top100.nq.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-nq.test.txt
bin/trec_eval -c -m success.100 wikipedia-dpr-100w.bm25top100.nq.test runs/run.lucene-inverted.wikipedia-dpr-100w.model-bm25.topics-nq.test.txt
```

## Effectiveness

With the above commands, you should be able to reproduce the following results:

| **Success@20**                                                         | **BM25 (default parameters)** |
|:-----------------------------------------------------------------------|:-----------------------------:|
| [DPR: Natural Questions Test](https://github.com/facebookresearch/DPR) | 0.6294                        |
| [DPR: TriviaQA Test](https://github.com/facebookresearch/DPR)          | 0.7641                        |
| [DPR: SQuAD Test](https://github.com/facebookresearch/DPR)             | 0.7109                        |
| [DPR: WebQuestions Test](https://github.com/facebookresearch/DPR)      | 0.6235                        |
| [DPR: CuratedTREC Test](https://github.com/facebookresearch/DPR)       | 0.8069                        |
| [EfficientQA: Natural Questions Test](https://efficientqa.github.io/)  | 0.6399                        |
| **Success@100**                                                        | **BM25 (default parameters)** |
| [DPR: Natural Questions Test](https://github.com/facebookresearch/DPR) | 0.7825                        |
| [DPR: TriviaQA Test](https://github.com/facebookresearch/DPR)          | 0.8315                        |
| [DPR: SQuAD Test](https://github.com/facebookresearch/DPR)             | 0.8184                        |
| [DPR: WebQuestions Test](https://github.com/facebookresearch/DPR)      | 0.7549                        |
| [DPR: CuratedTREC Test](https://github.com/facebookresearch/DPR)       | 0.8991                        |
| [EfficientQA: Natural Questions Test](https://efficientqa.github.io/)  | 0.7922                        |

## Reproduction Log[*](../../../docs/reproducibility.md)

To add to this reproduction log, modify [this template](../../../src/main/resources/reproduce/from-document-collection/docgen/wikipedia-dpr-100w-bm25.template) and run `bin/build.sh` to rebuild the documentation.
