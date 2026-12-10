/*
 * Anserini: A Lucene toolkit for reproducible information retrieval research
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.anserini.search;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import io.anserini.StdOutStdErrRedirectableLuceneTestCase;
import io.anserini.TestUtils;
import io.anserini.index.AbstractIndexer;
import io.anserini.index.IndexHnswDenseVectors;

/**
 * Tests for {@link SearchHnswDenseVectors}
 */
public class SearchHnswDenseVectorsTest extends StdOutStdErrRedirectableLuceneTestCase {
  private final List<String> indexPaths = new ArrayList<>();

  @BeforeClass
  public static void setupClass() {
    suppressJvmLogging();

    Configurator.setLevel(AbstractIndexer.class.getName(), Level.ERROR);
    Configurator.setLevel(IndexHnswDenseVectors.class.getName(), Level.ERROR);
    Configurator.setLevel(SearchHnswDenseVectors.class.getName(), Level.ERROR);
    Configurator.setLevel(HnswDenseSearcher.class.getName(), Level.ERROR);
  }

  @Before
  public void setUp() throws Exception {
    redirectStdOut();
    redirectStdErr();
    super.setUp();
  }

  @After
  public void tearDown() throws Exception {
    restoreStdOut();
    restoreStdErr();
    for (String indexPath : indexPaths) {
      FileUtils.deleteDirectory(new File(indexPath));
    }
    indexPaths.clear();
    super.tearDown();
  }

  private String newIndexPath(String prefix) {
    String indexPath = prefix + System.currentTimeMillis();
    indexPaths.add(indexPath);
    return indexPath;
  }

  @Test
  public void testEmptyInvocation() throws Exception {
    SearchHnswDenseVectors.main(new String[] {});
    assertTrue(err.toString().contains("Error"));
    assertTrue(err.toString().contains("is required"));
  }

  @Test
  public void testAskForHelp() throws Exception {
    SearchHnswDenseVectors.main(new String[] {"-options"});
    assertTrue(err.toString().contains("Options for"));
  }

  @Test
  public void testHitsExceedEfSearch() throws Exception {
    SearchHnswDenseVectors.main(new String[] {"-index", "/fake/path", "-topics", "unused", "-output", "unused", "-hits", "1000", "-efSearch", "100"});
    assertEquals("Error: -hits must be less than or equal to -efSearch (hits=1000, efSearch=100).\n", err.toString());
  }

  @Test
  public void testHitsEqualEfSearch() throws Exception {
    SearchHnswDenseVectors.main(new String[] {"-index", "/fake/path", "-topics", "unused", "-output", "unused", "-hits", "100", "-efSearch", "100"});
    assertEquals("Error: \"/fake/path\" does not appear to be a valid index.\n", err.toString());
  }

  @Test
  public void testDefaultHitsAndEfSearch() throws Exception {
    SearchHnswDenseVectors.Args args = new SearchHnswDenseVectors.Args();
    assertEquals(1000, args.hits);
    assertEquals(1000, args.efSearch);
    SearchHnswDenseVectors.main(new String[] {"-index", "/fake/path", "-topics", "unused", "-output", "unused"});
    assertEquals("Error: \"/fake/path\" does not appear to be a valid index.\n", err.toString());
  }

  @Test
  public void testNonexistentIndex() throws Exception {
    // Fake path that doesn't exist.
    String indexPath = createTempDir().resolve("nonexistent").toString();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2.jsonl",
        "-output", "target/run-" + System.currentTimeMillis(),
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};
    SearchHnswDenseVectors.main(searchArgs);

    assertEquals("Error: \"" + indexPath + "\" does not appear to be a valid index.\n", err.toString());
  }

  @Test
  public void testDirectoryWithoutIndex() throws Exception {
    // Path that does exist, but isn't an index.
    String indexPath = createTempDir().toString();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2.jsonl",
        "-output", "target/run-" + System.currentTimeMillis(),
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};
    SearchHnswDenseVectors.main(searchArgs);

    assertEquals("Error: \"" + indexPath + "\" does not appear to be a valid index.\n", err.toString());
  }

  @Test
  public void searchInvalidTopics() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "fake/topics/here",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};

    SearchHnswDenseVectors.main(searchArgs);

    assertEquals("Error: \"fake/topics/here\" does not refer to valid topics.\n", err.toString());
  }

  @Test
  public void searchInvalidReader() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2.jsonl",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "FakeJsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};

    SearchHnswDenseVectors.main(searchArgs);

    assertTrue(err.toString().contains("Error: Unable to load topic reader \"FakeJsonIntVector\""));
  }

  @Test
  public void searchInvalidTopicField() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2.jsonl",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "fake_field",
        "-efSearch", "1000",
        "-hits", "5"};

    SearchHnswDenseVectors.main(searchArgs);

    assertEquals("Error: Unable to read topic field \"fake_field\".\n", err.toString());
  }

  @Test
  public void searchInvalidGenerator() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2.jsonl",
        "-output", runfile,
        "-generator", "FakeVectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};

    SearchHnswDenseVectors.main(searchArgs);

    assertTrue(err.toString().contains("Error: Unable to load QueryGenerator \"FakeVectorQueryGenerator\"."));
  }

  @Test
  public void searchInvalidEncoder() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2.jsonl",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-encoder", "FakeEncoder",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};

    SearchHnswDenseVectors.main(searchArgs);

    assertTrue(err.toString().contains("Error: Unable to load Encoder \"FakeEncoder\"."));
  }

  @Test
  @SuppressWarnings("ResultOfMethodCallIgnored")
  public void testBasicAda2() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2.jsonl",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};
    SearchHnswDenseVectors.main(searchArgs);

    TestUtils.checkRunFileApproximate(runfile, new String[] {
        "160885 Q0 45 1 0.863064 Anserini",
        "160885 Q0 44 2 0.861596 Anserini",
        "160885 Q0 40 3 0.858651 Anserini",
        "160885 Q0 48 4 0.858514 Anserini",
        "160885 Q0 41 5 0.856265 Anserini",
        "867490 Q0 10 1 0.850331 Anserini",
        "867490 Q0 45 2 0.846281 Anserini",
        "867490 Q0 44 3 0.845236 Anserini",
        "867490 Q0 95 4 0.845013 Anserini",
        "867490 Q0 97 5 0.844905 Anserini"
    });

    new File(runfile).delete();
  }

  @Test
  @SuppressWarnings("ResultOfMethodCallIgnored")
  public void testBasicCosDpr() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/cosdpr-distil/json_vector/",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-cosdpr-distil.jsonl",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};
    SearchHnswDenseVectors.main(searchArgs);

    TestUtils.checkRunFileApproximate(runfile, new String[] {
        "2 Q0 208 1 0.578725 Anserini",
        "2 Q0 224 2 0.578704 Anserini",
        "2 Q0 384 3 0.573909 Anserini",
        "2 Q0 136 4 0.573040 Anserini",
        "2 Q0 720 5 0.571078 Anserini",
        "1048585 Q0 624 1 0.568415 Anserini",
        "1048585 Q0 120 2 0.563448 Anserini",
        "1048585 Q0 320 3 0.558943 Anserini",
        "1048585 Q0 232 4 0.550981 Anserini",
        "1048585 Q0 328 5 0.550971 Anserini"
    });

    new File(runfile).delete();
  }

  @Test
  @SuppressWarnings("ResultOfMethodCallIgnored")
  public void testBasicCosDprQuantized() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/cosdpr-distil/json_vector/",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100", "-quantize.sqv"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-cosdpr-distil.jsonl",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5"};
    SearchHnswDenseVectors.main(searchArgs);

    TestUtils.checkRunFileApproximate(runfile, new String[] {
        "2 Q0 208 1 0.578708 Anserini",
        "2 Q0 224 2 0.578514 Anserini",
        "2 Q0 384 3 0.573822 Anserini",
        "2 Q0 136 4 0.572750 Anserini",
        "2 Q0 720 5 0.571215 Anserini",
        "1048585 Q0 624 1 0.568440 Anserini",
        "1048585 Q0 120 2 0.563625 Anserini",
        "1048585 Q0 320 3 0.558964 Anserini",
        "1048585 Q0 232 4 0.551182 Anserini",
        "1048585 Q0 328 5 0.551052 Anserini"
    });

    new File(runfile).delete();
  }

  @Test
  @SuppressWarnings("ResultOfMethodCallIgnored")
  public void testBasicCosDprSpecifyTopicsAsSymbol() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/cosdpr-distil/json_vector/",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "dl19-passage",
        "-encoder", "CosDprDistil",
        "-output", runfile,
        "-efSearch", "1000",
        "-hits", "5"};
    SearchHnswDenseVectors.main(searchArgs);

    // Not checking content, just checking if the topics were loaded successfully.
    File f = new File(runfile);
    assertTrue(f.exists());
    f.delete();
  }

  @Test
  @SuppressWarnings("ResultOfMethodCallIgnored")
  public void testBasicWithOnnx() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/cosdpr-distil/json_vector/",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile;
    String[] searchArgs;

    runfile = "target/run-" + System.currentTimeMillis();
    searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-cosdpr-distil.tsv",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-encoder", "CosDprDistil",
        "-topicReader", "TsvInt",
        "-topicField", "title",
        "-efSearch", "1000",
        "-hits", "5"};
    SearchHnswDenseVectors.main(searchArgs);

    // Note output is slightly different from pre-encoded query vectors.
    TestUtils.checkRunFileApproximate(runfile, new String[] {
        "2 Q0 208 1 0.578723 Anserini",
        "2 Q0 224 2 0.578716 Anserini",
        "2 Q0 384 3 0.573913 Anserini",
        "2 Q0 136 4 0.573051 Anserini",
        "2 Q0 720 5 0.571061 Anserini",
        "1048585 Q0 624 1 0.568417 Anserini",
        "1048585 Q0 120 2 0.563483 Anserini",
        "1048585 Q0 320 3 0.558932 Anserini",
        "1048585 Q0 328 4 0.550985 Anserini",
        "1048585 Q0 232 5 0.550977 Anserini"
    });

    new File(runfile).delete();

    runfile = "target/run-" + System.currentTimeMillis();
    searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-cosdpr-distil.tsv",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        // This works regardless of whether we specify the suffix (Encoder) or not.
        "-encoder", "CosDprDistilEncoder",
        "-topicReader", "TsvInt",
        "-topicField", "title",
        "-efSearch", "1000",
        "-hits", "5"};
    SearchHnswDenseVectors.main(searchArgs);

    // Note output is slightly different from pre-encoded query vectors.
    TestUtils.checkRunFileApproximate(runfile, new String[] {
        "2 Q0 208 1 0.578723 Anserini",
        "2 Q0 224 2 0.578716 Anserini",
        "2 Q0 384 3 0.573913 Anserini",
        "2 Q0 136 4 0.573051 Anserini",
        "2 Q0 720 5 0.571061 Anserini",
        "1048585 Q0 624 1 0.568417 Anserini",
        "1048585 Q0 120 2 0.563483 Anserini",
        "1048585 Q0 320 3 0.558932 Anserini",
        "1048585 Q0 328 4 0.550985 Anserini",
        "1048585 Q0 232 5 0.550977 Anserini"
    });

    new File(runfile).delete();
  }

  @Test
  @SuppressWarnings("ResultOfMethodCallIgnored")
  public void testRemoveQuery() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2a.jsonl",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonStringVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-hits", "5",
        "-removeQuery"};
    SearchHnswDenseVectors.main(searchArgs);

    TestUtils.checkRunFileApproximate(runfile, new String[] {
        "10 Q0 45 1 0.846281 Anserini",
        "10 Q0 44 2 0.845236 Anserini",
        "10 Q0 95 3 0.845013 Anserini",
        "10 Q0 97 4 0.844905 Anserini",
        "45 Q0 44 1 0.861596 Anserini",
        "45 Q0 40 2 0.858651 Anserini",
        "45 Q0 48 3 0.858514 Anserini",
        "45 Q0 41 4 0.856265 Anserini"
    });

    new File(runfile).delete();
  }

  @Test
  @SuppressWarnings("ResultOfMethodCallIgnored")
  public void testPassage() throws Exception {
    String indexPath = newIndexPath("target/idx-sample-hnsw");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector2",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    String runfile = "target/run-" + System.currentTimeMillis();
    String[] searchArgs = new String[] {
        "-index", indexPath,
        "-topics", "src/test/resources/sample_topics/sample-topics.msmarco-passage-dev-openai-ada2.jsonl",
        "-output", runfile,
        "-generator", "VectorQueryGenerator",
        "-topicReader", "JsonIntVector",
        "-topicField", "vector",
        "-efSearch", "1000",
        "-selectMaxPassage",
        "-selectMaxPassage.hits", "5",
        "-hits", "10"};
    SearchHnswDenseVectors.main(searchArgs);

    TestUtils.checkRunFileApproximate(runfile, new String[] {
        "160885 Q0 44 1 0.863064 Anserini",
        "160885 Q0 40 2 0.858651 Anserini",
        "160885 Q0 48 3 0.858514 Anserini",
        "160885 Q0 a 4 0.856265 Anserini",
        "160885 Q0 46 5 0.849332 Anserini",
        "867490 Q0 10 1 0.850331 Anserini",
        "867490 Q0 44 2 0.846281 Anserini",
        "867490 Q0 b 3 0.845013 Anserini",
        "867490 Q0 40 4 0.837814 Anserini",
        "867490 Q0 46 5 0.837050 Anserini"
    });

    new File(runfile).delete();
  }
}
