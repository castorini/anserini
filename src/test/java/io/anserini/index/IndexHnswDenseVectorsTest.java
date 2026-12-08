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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.index.SegmentReader;
import org.apache.lucene.codecs.perfield.PerFieldKnnVectorsFormat;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.KnnFloatVectorQuery;
import org.apache.lucene.util.quantization.QuantizedVectorsReader;
import org.apache.lucene.util.quantization.QuantizedByteVectorValues;
import org.apache.lucene.util.quantization.QuantizedByteVectorValues.ScalarEncoding;
import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import io.anserini.StdOutStdErrRedirectableLuceneTestCase;
import io.anserini.index.generator.DenseVectorDocumentGenerator;

/**
 * Tests for {@link IndexHnswDenseVectors}
 */
public class IndexHnswDenseVectorsTest extends StdOutStdErrRedirectableLuceneTestCase {
  private final List<String> indexPaths = new ArrayList<>();

  @BeforeClass
  public static void setupClass() {
    suppressJvmLogging();

    Configurator.setLevel(AbstractIndexer.class.getName(), Level.ERROR);
    Configurator.setLevel(IndexCollection.class.getName(), Level.ERROR);
    Configurator.setLevel(IndexHnswDenseVectors.class.getName(), Level.ERROR);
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

    IndexHnswDenseVectors.main(indexArgs);
    assertTrue(err.toString().contains("Error"));
    assertTrue(err.toString().contains("is required"));
  }

  @Test
  public void testAskForHelp() throws Exception {
    IndexHnswDenseVectors.main(new String[] {"-options"});
    assertTrue(err.toString().contains("Options for"));
  }

  @Test(expected = IllegalArgumentException.class)
  public void testInvalidCollection() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "FakeJsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);
  }

  @Test(expected = IllegalArgumentException.class)
  public void testCollectionPath() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector_fake_path",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);
  }

  @Test(expected = IllegalArgumentException.class)
  public void testInvalidGenerator() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "FakeDenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);
  }

  @Test
  public void testDefaultGenerator() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);
    // If this succeeded, then the default -generator of InvertedDenseVectorDocumentGenerator must have worked.
  }

  @Test
  public void testJsonDenseVectorCollection() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);

    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertNotNull(results);
    assertEquals(100, results.get("documents"));
  }

  @Test
  public void testParquetFloat() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "ParquetDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/parquet/msmarco-passage-bge-base-en-v1.5.parquet-float/",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);

    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertNotNull(results);
    assertEquals(10, results.get("documents"));
  }

  @Test
  public void testSnowflakeParquetQuantized() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "ParquetDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/parquet/snowflake-msmarco-arctic-embed/",
        "-index", indexPath,
        "-threads", "1",
        "-docidField", "doc_id", "-vectorField", "embedding", "-normalizeVectors",
        "-quantize.sqv", "-quantize.bits", "4"
    };

    IndexHnswDenseVectors.main(indexArgs);

    try (IndexReader reader = IndexReaderUtils.getReader(indexPath)) {
      assertEquals(3, reader.numDocs());
      for (var leaf : reader.leaves()) {
        var vectors = leaf.reader().getFloatVectorValues(Constants.VECTOR);
        assertEquals(1024, vectors.dimension());
        var iterator = vectors.iterator();
        while (iterator.nextDoc() != org.apache.lucene.search.DocIdSetIterator.NO_MORE_DOCS) {
          float[] vector = vectors.vectorValue(iterator.index());
          double sumSquares = 0;
          for (float value : vector) {
            sumSquares += value * value;
          }
          assertEquals(1.0, Math.sqrt(sumSquares), 0.00001);
          assertFalse(leaf.reader().storedFields().document(iterator.docID()).get(Constants.ID).isEmpty());
        }
      }
    }
  }

  @Test
  public void testParquetDouble() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "ParquetDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/parquet/msmarco-passage-bge-base-en-v1.5.parquet-double/",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);

    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);

    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertNotNull(results);
    assertEquals(10, results.get("documents"));
  }

  @Test
  public void testNullVectorDense() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector_null",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    // Since the vector is null, we will specifically trigger the following error:
    //   Vector data is null or empty for document ID: 1
    // Explicitly suppress, since this is expected.
    Configurator.setLevel(DenseVectorDocumentGenerator.class.getName(), Level.OFF);

    IndexHnswDenseVectors.main(indexArgs);
    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);
    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertEquals(0, results.get("documents"));
  }

  @Test
  public void testNullVectorInverted() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector_null",
        "-index", indexPath,
        "-generator", "InvertedDenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100"
    };

    IndexHnswDenseVectors.main(indexArgs);
    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);
    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertEquals(0, results.get("documents"));
  }

  @Test
  public void testQuantizedSQV() throws Exception {
    String indexPath = newIndexPath("target/lucene-test-index.hnsw.");
    String[] indexArgs = new String[] {
        "-collection", "JsonDenseVectorCollection",
        "-input", "src/test/resources/sample_docs/openai_ada2/json_vector",
        "-index", indexPath,
        "-generator", "DenseVectorDocumentGenerator",
        "-threads", "1",
        "-M", "16", "-efC", "100", "-quantize.sqv"
    };

    IndexHnswDenseVectors.main(indexArgs);

    IndexReader reader = IndexReaderUtils.getReader(indexPath);
    assertNotNull(reader);

    Map<String, Object> results = IndexReaderUtils.getIndexStats(reader, Constants.VECTOR);
    assertNotNull(results);
    assertEquals(100, results.get("documents"));
  }

  @Test
  public void testQuantizationEncodings() throws Exception {
    // Include the omitted option to verify that the existing 8-bit default is preserved.
    for (Integer bits : new Integer[] {null, 1, 2, 4, 7, 8}) {
      String indexPath = newIndexPath("tmp/lucene-test-index.hnsw." + bits + ".");
      List<String> args = new ArrayList<>(List.of(
          "-collection", "ParquetDenseVectorCollection",
          "-input", "src/test/resources/sample_docs/parquet/msmarco-passage-bge-base-en-v1.5.parquet-float/",
          "-index", indexPath, "-threads", "1", "-M", "16", "-efC", "100", "-quantize.sqv"));
      if (bits != null) {
        args.addAll(List.of("-quantize.bits", bits.toString()));
      }
      IndexHnswDenseVectors.main(args.toArray(String[]::new));
      try (IndexReader reader = IndexReaderUtils.getReader(indexPath)) {
        assertEquals(10, reader.numDocs());
        for (var leaf : reader.leaves()) {
          var vectorsReader = ((PerFieldKnnVectorsFormat.FieldsReader)
              ((SegmentReader) leaf.reader()).getVectorReader()).getFieldReader(Constants.VECTOR);
          var vectors = (QuantizedByteVectorValues) ((QuantizedVectorsReader) vectorsReader)
              .getQuantizedVectorValues(Constants.VECTOR);
          assertEquals(bits == null ? ScalarEncoding.UNSIGNED_BYTE : ScalarEncoding.fromNumBits(bits),
              vectors.getScalarEncoding());
        }
        var values = reader.leaves().getFirst().reader().getFloatVectorValues(Constants.VECTOR);
        float[] query = values.vectorValue(0);
        assertEquals(3, new IndexSearcher(reader).search(
            new KnnFloatVectorQuery(Constants.VECTOR, query, 3), 3).scoreDocs.length);
      }
    }
  }

  @Test
  public void testInvalidQuantizationBits() throws Exception {
    for (int bits : new int[] {-1, 0, 3, 5, 6, 9}) {
      IndexHnswDenseVectors.Args args = quantizationArgs();
      args.quantizeSQV = true;
      args.quantizeBits = bits;
      IllegalArgumentException error = expectThrows(IllegalArgumentException.class,
          () -> new IndexHnswDenseVectors(args));
      assertTrue(error.getMessage().contains("must be one of"));
    }
  }

  @Test
  public void testQuantizationBitsRequiresSQV() throws Exception {
    IndexHnswDenseVectors.Args args = quantizationArgs();
    args.quantizeBits = 2;
    IllegalArgumentException error = expectThrows(IllegalArgumentException.class,
        () -> new IndexHnswDenseVectors(args));
    assertTrue(error.getMessage().contains("requires -quantize.sqv"));
  }

  private IndexHnswDenseVectors.Args quantizationArgs() {
    IndexHnswDenseVectors.Args args = new IndexHnswDenseVectors.Args();
    args.collectionClass = "ParquetDenseVectorCollection";
    args.input = "src/test/resources/sample_docs/parquet/msmarco-passage-bge-base-en-v1.5.parquet-float/";
    args.index = newIndexPath("tmp/lucene-test-index.hnsw.invalid.");
    return args;
  }
}
