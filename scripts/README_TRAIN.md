# Training KAnime CNN on your PC

Folder layout (put `scripts` next to `app`):

    project/
      app/src/main/assets/anime4k/   <- current shaders (used for comparison)
      scripts/                       <- this folder

## Setup
1. Python 3.10+ and ffmpeg with libx264 (check: `ffmpeg -encoders` lists libx264).
2. NVIDIA GPU: install the CUDA build of PyTorch using the command from pytorch.org.
   No NVIDIA GPU: `pip install torch` (training runs on CPU, slower).
3. `pip install numpy pillow`

## Train (run inside `scripts`)
    python train_kanime_cnn.py --tier low --steps 20000 --train-samples 8000
    python evaluate_kanime_cnn.py --tier low

- The first line it prints says `device: cuda` or `device: cpu`.
- Stop any time with Ctrl+C; rerun the same command to resume (saved every 500 steps).
- Start a fresh run with `--work ../build/run2` (give evaluate the same `--work`).
- Out of memory: lower `--batch` (GPU) or `--train-samples` (RAM, about 1 GB per 4000 while generating).
- Output: `../build/kanime_train/export/*.glsl`. Copy into the app only if evaluate shows it is better.
- `--tier mid` trains the KAnime AI (CNN) mid-high model.
