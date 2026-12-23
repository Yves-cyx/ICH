#!/usr/bin/env python3
"""Decode a saved, sound-enabled performance with PyAV and check the complete timeline."""
import argparse
from collections import defaultdict
from math import isfinite
from pathlib import Path

import av

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("movie", type=Path)
args = parser.parse_args()

with av.open(str(args.movie)) as source:
    assert len(source.streams.video) == len(source.streams.audio) == 1
    video, audio = source.streams.video[0], source.streams.audio[0]
    print(f"{video.name} {video.codec_context.width} x {video.codec_context.height}, {audio.name} {audio.codec_context.sample_rate} Hz")
    assert video.name == 'h264' and video.codec_context.width * 9 == video.codec_context.height * 20
    assert audio.name == "aac" and audio.codec_context.sample_rate >= 24000
    counts = defaultdict(int)
    times = defaultdict(list)
    durations = {}
    distinct = set()
    peak = 0.0
    for frame in source.decode(video=0, audio=0):
        assert frame.time is not None and not frame.is_corrupt
        if isinstance(frame, av.VideoFrame):
            tag = 'video'
            durations[tag] = 1/24
            if counts[tag] % 12 == 0:
                distinct.add(bytes(frame.reformat(width=16, height=8, format='gray').planes[0]))
        else:
            tag = 'audio'
            durations[tag] = frame.samples/frame.sample_rate
            waveform = memoryview(frame.planes[0]).cast("B")[:frame.samples*4].cast("f")
            if frame.format.name == "fltp":
                peak = max(peak, max(map(abs, waveform[::8])))
        if counts[tag]:
            interval = frame.time - times[tag][-1]
            assert 0 < interval < durations[tag]*1.6, (tag, frame.time, interval)
        counts[tag] += 1
        times[tag].append(frame.time)
    for tag, pts in times.items():
        print(f"{tag} decoded {counts[tag]} frames, {pts[0]:.4f} to {pts[-1]+durations[tag]:.4f} seconds")
    assert min(counts["audio"], counts["video"]) > 1
    v, a = times["video"], times["audio"]
    start = abs(v[0]-a[0])
    end = abs(v[-1]+durations["video"]-a[-1]-durations["audio"])
    fps = (len(v)-1)/(v[-1]-v[0])
    print(f"fps {fps:.3f}, audio peak {peak:.4f}, A/V endpoint differences {start*1000:.1f} ms, {end*1000:.1f} ms")
    assert len(distinct) > 4 and 23.9 < fps < 24.1
    assert isfinite(peak) and peak > 0.0001
    assert max(start, end) < .080
    print("PASS: both tracks decoded, non-static picture, audible signal and continuous timestamps.")
