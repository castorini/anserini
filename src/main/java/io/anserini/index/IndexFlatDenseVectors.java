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

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.lucene.codecs.KnnVectorsFormat;
import org.apache.lucene.codecs.lucene104.Lucene104Codec;
import org.apache.lucene.index.ConcurrentMergeScheduler;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.quantization.QuantizedByteVectorValues.ScalarEncoding;
import org.kohsuke.args4j.CmdLineException;
import org.kohsuke.args4j.CmdLineParser;
import org.kohsuke.args4j.Option;
import org.kohsuke.args4j.ParserProperties;

import io.anserini.collection.ParquetDenseVectorCollection;
import io.anserini.collection.SourceDocument;
import io.anserini.index.codecs.Anserini20FlatScalarQuantizedVectorsFormat;
import io.anserini.index.codecs.Anserini20FlatVectorsFormat;
import io.anserini.index.generator.DenseVectorDocumentGenerator;
import io.anserini.index.generator.LuceneDocumentGenerator;
import io.anserini.util.LoggingBootstrap;

public final class IndexFlatDenseVectors extends AbstractIndexer {
  private static final Logger LOG = LogManager.getLogger(IndexFlatDenseVectors.class);

  public static final class Args extends AbstractIndexer.Args {
    @Option(name = "-generator", metaVar = "[class]", usage = "Document generator class in io.anserini.index.generator.")
    public String generatorClass = DenseVectorDocumentGenerator.class.getSimpleName();

    @Option(name = "-quantize.sqv", usage = "Quantize vectors using ScalarQuantizedVectors.")
    public boolean quantizeSQV = false;

    @Option(name = "-quantize.bits", metaVar = "[num]", usage = "Bits per dimension for -quantize.sqv: 1, 2, 4, 7, or 8 (default: 8).")
    // Null distinguishes omission (default: 8) from explicit use, which requires -quantize.sqv.
    public Integer quantizeBits = null;

    @Option(name = "-docidField", metaVar = "[name]", usage = "Name of the document ID field in Parquet files.")
    public String docidField = "docid";

    @Option(name = "-vectorField", metaVar = "[name]", usage = "Name of the vector field in Parquet files.")
    public String vectorField = "vector";

    @Option(name = "-normalizeVectors", usage = "Normalize vectors to unit length.")
    public boolean normalizeVectors = false;
  }

  @SuppressWarnings("unchecked")
  public IndexFlatDenseVectors(Args args) {
    super(args);

    if (args.quantizeBits != null && !args.quantizeSQV) {
      throw new IllegalArgumentException("-quantize.bits requires -quantize.sqv.");
    }
    if (args.quantizeBits != null && args.quantizeBits != 1 && args.quantizeBits != 2
        && args.quantizeBits != 4 && args.quantizeBits != 7 && args.quantizeBits != 8) {
      throw new IllegalArgumentException("-quantize.bits must be one of 1, 2, 4, 7, or 8.");
    }
    final ScalarEncoding encoding = args.quantizeBits == null
        ? ScalarEncoding.UNSIGNED_BYTE : ScalarEncoding.fromNumBits(args.quantizeBits);

    try {
      super.generatorClass = (Class<LuceneDocumentGenerator<? extends SourceDocument>>) Class.forName("io.anserini.index.generator." + args.generatorClass);
    } catch (Exception e) {
      throw new IllegalArgumentException(String.format("Unable to load generator class \"%s\".", args.generatorClass));
    }

    if (collection instanceof ParquetDenseVectorCollection) {
      ((ParquetDenseVectorCollection) collection).withDocidField(args.docidField).withVectorField(args.vectorField).withNormalizeVectors(args.normalizeVectors);
    }

    try {
      final Directory dir = FSDirectory.open(Paths.get(args.index));
      final IndexWriterConfig config;

      if (args.quantizeSQV) {
        config = new IndexWriterConfig().setCodec(
            new Lucene104Codec() {
              @Override
              public KnnVectorsFormat getKnnVectorsFormatForField(String field) {
                return new Anserini20FlatScalarQuantizedVectorsFormat(encoding);
              }
            });
      } else {
        config = new IndexWriterConfig().setCodec(
            new Lucene104Codec() {
              @Override
              public KnnVectorsFormat getKnnVectorsFormatForField(String field) {
                return new Anserini20FlatVectorsFormat();
              }
            });
      }

      config.setOpenMode(IndexWriterConfig.OpenMode.CREATE);
      config.setRAMBufferSizeMB(args.memoryBuffer);
      config.setUseCompoundFile(false);
      config.setMergeScheduler(new ConcurrentMergeScheduler());

      this.writer = new IndexWriter(dir, config);
    } catch (Exception e) {
      throw new IllegalArgumentException(String.format("Unable to create IndexWriter: %s", e.getMessage()));
    }

    LOG.info("IndexFlatDenseVectors settings:");
    LOG.info(" + Generator: " + args.generatorClass);
    LOG.info(" + ScalarQuantizedVectors? " + args.quantizeSQV);
    if (args.quantizeSQV) {
      LOG.info(" + Scalar quantization encoding: " + encoding);
    }
    LOG.info(" + Document ID field: " + args.docidField);
    LOG.info(" + Vector field: " + args.vectorField);
    LOG.info(" + Normalize vectors? " + args.normalizeVectors);
  }

  public static void main(String[] args) throws Exception {
    LoggingBootstrap.installJulToSlf4jBridge();

    Args indexArgs = new Args();
    CmdLineParser parser = new CmdLineParser(indexArgs, ParserProperties.defaults().withUsageWidth(120));

    try {
      parser.parseArgument(args);
    } catch (CmdLineException e) {
      if (indexArgs.options) {
        System.err.printf("Options for %s:\n\n", IndexFlatDenseVectors.class.getSimpleName());
        parser.printUsage(System.err);

        List<String> required = new ArrayList<>();
        parser.getOptions().forEach((option) -> {
          if (option.option.required()) {
            required.add(option.option.toString());
          }
        });

        System.err.printf("\nRequired options are %s\n", required);
      } else {
        System.err.printf("Error: %s. For help, use \"-options\" to print out information about options.\n", e.getMessage());
      }

      return;
    }

    new IndexFlatDenseVectors(indexArgs).run();
  }
}
