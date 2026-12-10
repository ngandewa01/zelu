# Adds a soft synthesised soundtrack to the story video (docs/store/video/zelu-story-1080x1920.mp4).
# The track is generated here, so nothing is licensed or downloaded: an ambient pad under the whole film,
# plus short UI sounds placed on the moments the story shows (bank texts arriving, callouts popping, the bill
# toast, the privacy checks, and a chime on the end card). Timings match make-story-video.mjs.
#
# Run it on the silent recording (make-story-video.mjs output), or again on a video that already has audio:
# it always takes the video stream and replaces any audio.
#   python3 docs/store/add-story-audio.py
# Needs numpy and ffmpeg.
import os, subprocess, tempfile, wave
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
VIDEO = os.path.join(HERE, 'video', 'zelu-story-1080x1920.mp4')
RATE = 44100
DUR = 40.0

def tone(freq, length, decay, amp=1.0):
    t = np.arange(int(length * RATE)) / RATE
    return amp * np.exp(-decay * t) * np.sin(2 * np.pi * freq * t)

def mix(*parts):
    # Sum sounds of different lengths, padding the shorter ones with silence.
    n = max(len(p) for p in parts)
    out = np.zeros(n)
    for p in parts:
        out[:len(p)] += p
    return out

def place(track, sound, at, gain=1.0):
    i = int(at * RATE)
    n = min(len(sound), len(track) - i)
    if n > 0:
        track[i:i + n] += gain * sound[:n]

def pad(total):
    # A slow, warm chord bed (A minor, with a soft fade in and out), gently detuned for width.
    t = np.arange(int(total * RATE)) / RATE
    chord = [110.0, 164.81, 220.0, 261.63, 329.63]
    out = np.zeros_like(t)
    for k, f in enumerate(chord):
        for d in (-0.6, 0.6):
            out += np.sin(2 * np.pi * (f + d) * t + k) / len(chord)
    env = np.minimum(1, t / 3.0) * np.minimum(1, (total - t) / 4.0)
    swell = 0.85 + 0.15 * np.sin(2 * np.pi * t / 9.0)
    return 0.10 * out * env * swell

def sfx(kind):
    if kind == 'sms':      # soft notification ping
        return mix(0.5 * tone(1568, 0.5, 9), 0.25 * tone(2349, 0.4, 12))
    if kind == 'pop':      # callout pops in
        return mix(0.45 * tone(660, 0.16, 28), 0.2 * tone(990, 0.12, 36))
    if kind == 'toast':    # bill reminder
        return mix(0.5 * tone(880, 0.35, 10), 0.3 * tone(1318, 0.3, 12))
    if kind == 'tick':     # check mark
        return 0.4 * tone(1200, 0.1, 40)
    if kind == 'chime':    # closing chime, a rising major triad
        notes = [523.25, 659.25, 783.99, 1046.5]
        s = np.zeros(int(2.4 * RATE))
        for k, f in enumerate(notes):
            place(s, tone(f, 1.8, 2.2, 0.5), k * 0.16)
        return s
    raise ValueError(kind)

# Moments from make-story-video.mjs (seconds from the start of the film).
EVENTS = [
    ('sms', 0.3), ('sms', 0.9), ('sms', 1.5),        # three bank texts arrive
    ('pop', 6.3),                                     # home callout
    ('pop', 11.3),                                    # spend callout
    ('pop', 16.3),                                    # habits callout
    ('toast', 21.1),                                  # bill reminder
    ('pop', 26.3),                                    # accounts callout
    ('tick', 30.7), ('tick', 31.3), ('tick', 31.9),   # privacy checks
    ('chime', 34.7),                                  # end card
]

def main():
    track = pad(DUR)
    for kind, at in EVENTS:
        place(track, sfx(kind), at, gain=0.9)
    track = np.clip(track, -1, 1)
    stereo = np.stack([track, track], axis=1)
    pcm = (stereo * 32767).astype('<i2').tobytes()

    tmp = tempfile.mkdtemp(prefix='zelu-audio-')
    wav = os.path.join(tmp, 'track.wav')
    with wave.open(wav, 'wb') as w:
        w.setnchannels(2); w.setsampwidth(2); w.setframerate(RATE); w.writeframes(pcm)

    out = VIDEO + '.tmp.mp4'
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', VIDEO, '-i', wav,
                    '-map', '0:v:0', '-map', '1:a:0', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '160k',
                    '-shortest', '-movflags', '+faststart', out], check=True)
    os.replace(out, VIDEO)
    print('wrote audio into', VIDEO)

if __name__ == '__main__':
    main()
