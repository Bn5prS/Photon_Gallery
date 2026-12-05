package com.inferno.gallery.data.ai

/**
 * Single source of truth for the PaddleOCR PP-OCRv5 Mobile ONNX models (Apache License 2.0).
 *
 * Official PaddlePaddle Hugging Face repositories:
 * - Detector:   `PaddlePaddle/PP-OCRv5_mobile_det_onnx` (~4.6 MB, DBNet, BGR ImageNet norm)
 * - Recognizer: `PaddlePaddle/PP-OCRv5_mobile_rec_onnx` (~15.8 MB, multilingual Latin/CJK/JP/handwriting, BGR [-1, 1])
 * - Dictionary: bundled in `assets/models/ppocrv5_dict.txt` (18,383 chars -> 18,385 CTC classes with blank + space)
 */
object OcrModelRegistry {

    const val MODEL_DIR = "ocr_models_v1"

    const val DET_MODEL_NAME = "ppocrv5_mobile_det.onnx"
    const val DET_MODEL_URL = "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx/resolve/main/inference.onnx"
    const val DET_MODEL_SHA256 = "a431985659dc921974177a95adcfbb90fd9e51989a5e04d70d0b75f597b6e61d"
    const val DET_MODEL_SIZE = 4_826_518L

    const val REC_MODEL_NAME = "ppocrv5_mobile_rec.onnx"
    const val REC_MODEL_URL = "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_rec_onnx/resolve/main/inference.onnx"
    const val REC_MODEL_SHA256 = "da72dc72ca4dc220df0dfde68c1dedc31c58d3e76a25871122e5056227d50092"
    const val REC_MODEL_SIZE = 16_534_782L

    const val TOTAL_MODEL_SIZE = DET_MODEL_SIZE + REC_MODEL_SIZE // 21,361,300 bytes (~20.4 MB)

    const val DICT_ASSET_PATH = "models/ppocrv5_dict.txt"
    const val DICT_CHAR_COUNT = 18_383
    const val VOCAB_SIZE = 18_385 // [0]=blank, [1..18383]=dict chars, [18384]=" "

    // Official PP-OCRv5_mobile_det inference.yml parameters
    const val DET_LIMIT_SIDE_LEN = 960
    const val DET_INDEX_LIMIT_SIDE_LEN = 736
    const val DET_THRESH = 0.30f
    const val DET_BOX_THRESH = 0.55f
    const val DET_UNCLIP_RATIO = 1.5f
    const val DET_MAX_CANDIDATES = 400

    // Official PP-OCRv5_mobile_rec inference.yml parameters
    const val REC_IMG_HEIGHT = 48
    const val REC_DEFAULT_WIDTH = 320
    const val REC_MAX_WIDTH = 2048
    const val REC_BATCH_SIZE = 12
    const val REC_SCORE_THRESH = 0.50f

    // More permissive thresholds for on-demand DetailScreen highlighting of already-matched images
    const val HIGHLIGHT_LONG_ASPECT_DET_LIMIT = 1280
    const val HIGHLIGHT_DET_BOX_THRESH = 0.42f
    const val HIGHLIGHT_DET_MAX_CANDIDATES = 450
    const val HIGHLIGHT_REC_SCORE_THRESH = 0.35f

    // Fast interactive profile for fullscreen photo-viewer text selection & first-pass highlight
    const val VIEWER_MAX_DIM = 1280
    const val VIEWER_DET_LIMIT_SIDE_LEN = 640
    const val VIEWER_LONG_ASPECT_DET_LIMIT = 896
    const val VIEWER_DET_BOX_THRESH = 0.50f
    const val VIEWER_DET_MAX_CANDIDATES = 180
    const val VIEWER_REC_BATCH_SIZE = 4
    const val VIEWER_REC_MAX_WIDTH = 960
    const val VIEWER_REC_SCORE_THRESH = 0.40f
}
