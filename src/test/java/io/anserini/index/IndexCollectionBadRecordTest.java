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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPOutputStream;

import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexReader;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.tests.util.LuceneTestCase;
import org.junit.Test;
import org.kohsuke.args4j.CmdLineParser;

import io.anserini.StdOutStdErrRedirectableLuceneTestCase;

/** One bad record in a file must not take the rest of the file with it, and must show up in the error counter. */
@LuceneTestCase.SuppressSysoutChecks(bugUrl = "indexer logs one line for every bad record")
public class IndexCollectionBadRecordTest extends StdOutStdErrRedirectableLuceneTestCase {
  private static final String GOOD_1 = "{\"id\": \"d1\", \"contents\": \"one\"}";
  private static final String GOOD_2 = "{\"id\": \"d2\", \"contents\": \"two\"}";
  private static final String GOOD_3 = "{\"id\": \"d3\", \"contents\": \"three\"}";

  @Test
  public void documentWithoutContents() throws Exception {
    assertIndexed("JsonCollection", 3, 1, GOOD_1, "{\"id\": \"bad\", \"text\": \"x\"}", GOOD_2, GOOD_3);
  }

  @Test
  public void documentWithoutId() throws Exception {
    assertIndexed("JsonCollection", 3, 1, "{\"contents\": \"x\"}", GOOD_1, GOOD_2, GOOD_3);
  }

  @Test
  public void recordThatIsNotAnObject() throws Exception {
    assertIndexed("JsonCollection", 3, 1, GOOD_1, "\"x\"", GOOD_2, GOOD_3);
  }

  @Test
  public void recordRejectedByTheParser() throws Exception {
    // BeirFlatCollection fails while building the document, i.e., inside the file iterator.
    assertIndexed("BeirFlatCollection", 2, 1,
        "{\"_id\": \"d1\", \"title\": \"t\", \"text\": \"one\"}",
        "{\"_id\": \"bad\", \"text\": \"no title\"}",
        "{\"_id\": \"d2\", \"title\": \"t\", \"text\": \"two\"}");
  }

  @Test
  public void truncatedGzipFileIsCountedAsError() throws Exception {
    StringBuilder docs = new StringBuilder();
    for (int i = 0; i < 20000; i++) {
      docs.append("{\"id\": \"d").append(i).append("\", \"contents\": \"document ").append(i).append("\"}\n");
    }
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
      gzip.write(docs.toString().getBytes(StandardCharsets.UTF_8));
    }

    Path input = createTempDir("input");
    Files.write(input.resolve("docs.jsonl.gz"), Arrays.copyOf(bytes.toByteArray(), bytes.size() / 2));
    IndexCollection indexer = index("JsonCollection", input, createTempDir("index"));

    assertEquals(1, indexer.counters.errors.get());
    assertTrue(indexer.counters.indexed.get() > 0);
  }

  @Test
  public void closedWriterStopsTheFileAtTheFirstDocument() throws Exception {
    Path input = createTempDir("input");
    Files.write(input.resolve("docs.jsonl"), Arrays.asList(GOOD_1, GOOD_2, GOOD_3), StandardCharsets.UTF_8);
    IndexCollection indexer = create("JsonCollection", input, createTempDir("index"));

    // A writer that is no longer usable is not a problem with any one document.
    indexer.writer.close();
    indexer.processSegments(indexer.collection.getSegmentPaths(), new AtomicInteger());

    assertEquals(1, indexer.counters.errors.get());
    assertEquals(0, indexer.counters.indexed.get());
  }

  private void assertIndexed(String collection, int documents, int errors, String... lines) throws Exception {
    Path input = createTempDir("input");
    Files.write(input.resolve("docs.jsonl"), Arrays.asList(lines), StandardCharsets.UTF_8);
    Path index = createTempDir("index");

    IndexCollection indexer = index(collection, input, index);

    assertEquals(documents, indexer.counters.indexed.get());
    assertEquals(errors, indexer.counters.errors.get());
    try (FSDirectory directory = FSDirectory.open(index); IndexReader reader = DirectoryReader.open(directory)) {
      assertEquals(documents, reader.numDocs());
    }
  }

  private IndexCollection index(String collection, Path input, Path index) throws Exception {
    IndexCollection indexer = create(collection, input, index);
    indexer.run();
    return indexer;
  }

  private IndexCollection create(String collection, Path input, Path index) throws Exception {
    IndexCollection.Args args = new IndexCollection.Args();
    new CmdLineParser(args).parseArgument("-collection", collection, "-input", input.toString(),
        "-index", index.toString(), "-generator", "DefaultLuceneDocumentGenerator", "-threads", "1");
    return new IndexCollection(args);
  }
}
