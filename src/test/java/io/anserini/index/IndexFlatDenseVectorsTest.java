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

package io.anserini.index;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.lucene.codecs.lucene104.Lucene104ScalarQuantizedVectorsFormat;
import org.apache.lucene.codecs.lucene104.Lucene104ScalarQuantizedVectorsReader;
import org.apache.lucene.codecs.perfield.PerFieldKnnVectorsFormat;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.SegmentReadState;
import org.apache.lucene.index.SegmentReader;
import org.apache.lucene.index.VectorSimilarityFunction;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.KnnFloatVectorQuery;
import org.apache.lucene.store.IOContext;
import org.apache.lucene.util.quantization.QuantizedByteVectorValues.ScalarEncoding;
import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import io.anserini.StdOutStdErrRedirectableLuceneTestCase;

/**
 * Tests for {@link IndexFlatDenseVectors}
 */
public class IndexFlatDenseVectorsTest extends StdOutStdErrRedirectableLuceneTestCase {
  private final List<String> indexPaths = new ArrayList<>();

  @BeforeClass
  public static void setupClass() {
    suppressJvmLogging();

    Configurator.setLevel(AbstractIndexer.class.getName(), Level.ERROR);
    Configurator.setLevel(IndexFlatDenseVectors.class.getName(), Level.ERROR);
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
    String[] indexArgs = new String[] {};

    IndexFlatDenseVectors.main(indexArgs);
    assertTrue(err.toString().contains("Error"));
    assertTrue(err.toString().contains("is required"));
  }

  @Test
  public void testAskForHelp() throws Exception {
    IndexFlatDenseVectors.main(new String[] {"-options"});
    assertTrue(err.toString().contains("Options for"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void testInvalidCollection() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.flat.");
    String[] indexArgs = new String[] {
        "-collection", "FakeJsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1"
    };

    IndexFlatDenseVectors.main(indexArgs);
  }

  @Test(expected = IllegalArgumentException.class)
  public void testCollectionPath() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.flat.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector_fake_path",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1"
    };

    IndexFlatDenseVectors.main(indexArgs);
  }

  @Test(expected = IllegalArgumentException.class)
  public void testInvalidGenerator() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.flat.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "FakeDenseVectorDocumentGenerator",
        "-threads", "1"
    };

    IndexFlatDenseVectors.main(indexArgs);
  }

  @Test
  public void testDefaultGenerator() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.flat.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-threads", "1"
    };

    IndexFlatDenseVectors.main(indexArgs);
    // If this succeeded, then the default -generator of DenseVectorDocumentGenerator must have worked.
  }

  @Test
  public void testJsonDenseVectorCollection() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.flat.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1"
    };

    IndexFlatDenseVectors.main(indexArgs);

    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);

    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertNotNull(results);
    assertEquals(100, results.get("documents"));
  }

  @Test
  public void testParquetFloat() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.flat.");
    String[] indexArgs = new String[] {
        "-collection", "ParquetDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/parquet/msmarco-passage-bge-base-en-v1.5.parquet-float/",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1"
    };

    IndexFlatDenseVectors.main(indexArgs);

    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);

    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertNotNull(results);
    assertEquals(10, results.get("documents"));
  }

  @Test
  public void testParquetDouble() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.flat.");
    String[] indexArgs = new String[] {
        "-collection", "ParquetDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/parquet/msmarco-passage-bge-base-en-v1.5.parquet-double/",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1"
    };

    IndexFlatDenseVectors.main(indexArgs);

    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);

    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertNotNull(results);
    assertEquals(10, results.get("documents"));
  }

  @Test
  public void testQuantizedInt8() throws Exception {
    checkQuantizedIndex(indexWith("-quantize.sqv"), ScalarEncoding.UNSIGNED_BYTE);
  }

  @Test
  public void testQuantizedEncodingsAndScores() throws Exception {
    for (int bits : new int[] {1, 2, 4, 7, 8}) {
      String path = indexWith("-quantize.sqv", "-quantize.bits", Integer.toString(bits));
      checkQuantizedIndex(path, ScalarEncoding.fromNumBits(bits));
    }
  }

  private void checkQuantizedIndex(String path, ScalarEncoding encoding) throws IOException {
    try (IndexReader reader = IndexReaderUtils.getReader(path);
         var lucene = openWithLucene((SegmentReader) getOnlyLeafReader(reader))) {
      assertEquals(100, IndexReaderUtils.getIndexStats(reader, Constants.VECTOR).get("documents"));
      assertEquals(encoding, lucene.getQuantizedVectorValues(Constants.VECTOR).getScalarEncoding());

      var vectors = lucene.getFloatVectorValues(Constants.VECTOR);
      float[] target = vectors.vectorValue(0).clone();
      var expected = lucene.getRandomVectorScorer(Constants.VECTOR, target);
      var query = new KnnFloatVectorQuery(Constants.VECTOR, target, 100);
      var hits = new IndexSearcher(reader).search(query, 100).scoreDocs;
      assertEquals(100, hits.length);

      boolean differsFromFloat = false;
      for (var hit : hits) {
        // Every document in this sample has a vector, so ordinals match docids.
        assertEquals(encoding.toString(), expected.score(hit.doc), hit.score, 0.0f);
        differsFromFloat |= hit.score != VectorSimilarityFunction.DOT_PRODUCT.compare(target, vectors.vectorValue(hit.doc));
      }
      assertTrue("All scores matched the original floats for " + encoding, differsFromFloat);
    }
  }

  // Opens the index with Lucene's own reader, so the expected scores don't come from Anserini's search code.
  private static Lucene104ScalarQuantizedVectorsReader openWithLucene(SegmentReader segment) throws IOException {
    var field = segment.getFieldInfos().fieldInfo(Constants.VECTOR);
    String suffix = field.getAttribute(PerFieldKnnVectorsFormat.PER_FIELD_FORMAT_KEY) + "_"
        + field.getAttribute(PerFieldKnnVectorsFormat.PER_FIELD_SUFFIX_KEY);
    SegmentReadState state = new SegmentReadState(segment.directory(), segment.getSegmentInfo().info,
        segment.getFieldInfos(), IOContext.DEFAULT, suffix);
    return (Lucene104ScalarQuantizedVectorsReader) new Lucene104ScalarQuantizedVectorsFormat().fieldsReader(state);
  }

  @Test
  public void testInvalidQuantizationBits() throws Exception {
    for (int bits : new int[] {-1, 0, 3, 5, 6, 9}) {
      var error = expectThrows(IllegalArgumentException.class,
          () -> indexWith("-quantize.sqv", "-quantize.bits", Integer.toString(bits)));
      assertTrue(error.getMessage().contains("must be one of"));
    }
  }

  @Test
  public void testQuantizationBitsRequiresSQV() throws Exception {
    // Passing the default explicitly still requires -quantize.sqv.
    var error = expectThrows(IllegalArgumentException.class, () -> indexWith("-quantize.bits", "8"));
    assertTrue(error.getMessage().contains("requires -quantize.sqv"));
  }

  private String indexWith(String... options) throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.flat.");
    List<String> args = new ArrayList<>(List.of(
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath, "-generator", "DenseVectorDocumentGenerator", "-threads", "1"));
    args.addAll(List.of(options));
    IndexFlatDenseVectors.main(args.toArray(String[]::new));
    return indexPath;
  }
}
