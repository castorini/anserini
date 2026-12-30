# Anserini Dev Environment Installation for Users

You'll need Java 21 and Maven 3.9+ to build Anserini.
Clone our repo then build with `bin/build.sh`.
The script is just a wrapper around Maven:

```bash
mvn clean package
```

With that, you should be ready to go.

## GPU Query Encoding

ONNX encoders, including `ArcticEmbedLEncoder`, first attempt to initialize CUDA device 0.
CUDA sessions disable TF32 to keep float32 inference close to CPU results without relaxing embedding test tolerances.
If CUDA registration or session creation fails, they log the reason and create a CPU session.
The default build includes the CPU runtime and therefore falls back to CPU.

To build with the CUDA-enabled ONNX Runtime on Linux x64 or Windows x64:

```bash
mvn clean package -Donnxruntime.artifactId=onnxruntime_gpu
```

ONNX Runtime is pinned to 1.32.0. Its Linux x64 Java GPU package links against CUDA 13
libraries, including `libcublasLt.so.13`, `libcublas.so.13`, `libcudart.so.13`, and `libcurand.so.10`.
Install the compatible NVIDIA libraries and make their directories visible through `LD_LIBRARY_PATH`; see the
[ONNX Runtime CUDA requirements](https://onnxruntime.ai/docs/execution-providers/CUDA-ExecutionProvider.html#requirements).
Libraries installed in a Python environment are not automatically visible to Java.
If `libcurand.so.10` is missing from a CUDA 13 Python environment, install it with `python -m pip install nvidia-curand`.
For example, when the active Python environment provides NVIDIA packages:

```bash
ort_libs=$(python - <<'PY'
import site
from pathlib import Path

print(":".join(sorted({str(p.parent) for root in site.getsitepackages()
                       for p in (Path(root) / "nvidia").rglob("*.so*")})))
PY
)

LD_LIBRARY_PATH="$ort_libs${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" \
  mvn -Donnxruntime.artifactId=onnxruntime_gpu \
      -Dtest=ArcticEmbedLEncoderInferenceTest test
```

Check the log for `ONNX encoder initialized with CUDA device 0 (TF32 disabled)`; a passing test alone can also indicate CPU fallback.
The GPU runtime replaces the CPU runtime dependency; do not include both artifacts on the classpath.
This accelerates model inference for query encoding; Lucene retrieval still runs on CPU.
Fallback applies during session initialization, not to failures during an encoding call.

<details>
<summary>Windows tips</summary>

If you are using Windows, please use WSL2 to build Anserini.
Please refer to the [WSL2 Installation](https://learn.microsoft.com/en-us/windows/wsl/install) document to install WSL2 if you haven't already.

Note that on Windows without WSL2, tests may fail due to encoding issues, see [#1466](https://github.com/castorini/anserini/issues/1466).
A simple workaround is to skip tests by adding `-Dmaven.test.skip=true` to the above `mvn` command.
See [#1121](https://github.com/castorini/pyserini/discussions/1121) for additional discussions on debugging Windows build errors.

</details>
