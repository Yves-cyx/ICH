"""Rebuild the original waterfall score and Foley with Python 3, numpy and soundfile.
Only the generated Ogg files are required at runtime. No recorded samples are used.
"""
from pathlib import Path

import numpy as np
import soundfile as sf

ROOT = Path(__file__).resolve().parents[1] / "android/app/src/main/res/raw"
RATE = 24000
TAU = 2 * np.pi
rng = np.random.default_rng(2917)


def clock(seconds):
    return np.arange(round(seconds * RATE)) / RATE


def noise(t, low, high):
    f = np.fft.rfftfreq(t.size, 1 / RATE)
    band = np.minimum(1, f / low)**2 / (1 + (f / high)**4)
    wave = np.fft.irfft(np.fft.rfft(rng.standard_normal(t.size)) * band, t.size)
    return wave / wave.std()


def env(t, attack, release):
    return (1 - np.exp(-t / attack)) * np.exp(-t / release)


def add(track, when, sound, gain=1, loop=False):
    start = round(when * RATE)
    if loop:
        idx = (start + np.arange(sound.size)) % track.size
        track[idx] += sound * gain
    elif start < track.size:
        n = min(track.size - start, sound.size)
        track[start:start+n] += sound[:n] * gain


def room(track, loop=False):
    wet = np.zeros_like(track)
    for seconds, gain in [(.041, .13), (.078, -.085), (.14, .073), (.227, .055), (.309, -.038)]:
        add(wet, seconds, track, gain, loop)
    return track + wet


def save(name, track, peak=.80, loop=False):
    track = track - track.mean(axis=0)
    if not loop:
        track[-600:] *= np.linspace(1, 0, 600)
    track = np.tanh(track / np.max(abs(track)) * 1.4) * peak / np.tanh(1.4)
    # SoundPool places a limit on decoded samples. Keep even the long beds below 900 KiB.
    assert track.size * 2 < 900 * 1024
    path = ROOT / ("waterfall_" + name + ".ogg")
    sf.write(path, track, RATE, subtype="VORBIS")
    print(name, len(track) / RATE, path.stat().st_size)


def string(midi, bend=0):
    t = clock(2.8)
    f = 440 * 2**((midi - 69) / 12)
    slide = np.exp(-((t-.23)/.085)**2) * bend
    phase = TAU / RATE * np.cumsum(f * (1 + .006*np.exp(-t*60) + slide))
    tone = np.zeros_like(t)
    for n in range(1, min(14, int(10500 / f))):
        p = n * phase * (1 + .000077*n*n)
        ring = np.sin(p) + .22*np.sin(p*1.002)
        tone += ring * np.sin(.52*n) / n * env(t, .002, .93/(1+.19*n*n))
    return tone + .11*noise(t, 700, 4700)*env(t, .0008, .009)


def flute(midi, duration):
    t = clock(duration)
    f = 440 * 2**((midi - 69) / 12)
    breath = noise(t, 1300, 4400)
    onset = np.exp(-t/.029)
    freq = f * (1-.028*onset+.004*np.sin(5.2*TAU*t)*(1-np.exp(-4*t)))
    p = TAU / RATE * np.cumsum(freq)
    note = np.sin(p) + .18*np.sin(2*p) + .11*np.sin(3*p) + (.021+.10*onset)*breath
    return note * (1-np.exp(-t/.058)) * np.minimum(1, (duration-t)/.17)


def theme():
    # Original D pentatonic, two eight-second phrases, with room for the player's cues.
    bed = np.zeros_like(clock(16))
    for time, key, gain in [(0,38,.70),(.022,57,.84),(.73,62,.81),(1.04,64,.46),
                            (1.49,66,.70),(2.8,57,.42),(3.71,54,.38),(4,45,.57),
                            (5.49,62,.45),(6.74,52,.49),(7.54,57,.43),(8,47,.56),
                            (8.04,66,.76),(8.72,69,.62),(9.00,71,.40),(9.49,69,.60),
                            (10.22,66,.40),(10.75,64,.44),(11.5,57,.46),(12,38,.68),
                            (12.03,62,.51),(13.5,54,.44),(14.52,57,.50),(15.0,50,.4)]:
        add(bed, time, string(key, .054 if time in (1.49,9.49) else 0), gain, True)
    for time, key, length in [(3.95,76,.53),(4.49,78,.84),(5.33,76,.38),
                              (5.7,74,1.10),(11.93,71,.48),(12.4,69,.92),(13.3,66,1.12)]:
        add(bed, time, flute(key, length), .17, True)
    save("theme", room(bed, True), .70, True)


def waterfall():
    t = clock(7.5)
    common = .55*noise(t, 125, 480) + .35*noise(t, 820, 2800)
    channels = []
    for side in range(2):
        water = common + .30*noise(t, 480, 2500) + .105*noise(t, 3400, 8200)
        water *= 1+.11*np.sin(TAU*3*t/7.5+side)+.047*np.cos(TAU*7*t/7.5)
        for _ in range(120):
            add(water, rng.uniform(0,7.5), drop(rng.uniform(400,1800)), rng.uniform(.06,.43), True)
        channels.append(water)
    save("falls", np.column_stack(channels), .60, True)


def drop(freq):
    t = clock(.17)
    return np.sin(TAU*freq*t*(1+2*t)) * env(t,.001,.019)


def wood(freq):
    t = clock(.13)
    phase = t * TAU * freq
    return (np.sin(phase) + .62*np.sin(1.68*phase) + .62*noise(t,900,5300)) * env(t,.0006,.011)


def drum(freq):
    t = clock(.6)
    p = TAU*freq*(t+.014*(1-np.exp(-46*t)))
    return (np.sin(p)+.3*np.sin(1.59*p)+.12*np.sin(2.18*p))*env(t,.0013,.105) + .31*wood_noise(t)


def wood_noise(t):
    return noise(t,320,3700)*env(t,.0005,.011)


def gong(freq):
    t = clock(2.65)
    # Inharmonic modes of a bronze disc, a rising pitch and a soft beating tail.
    p = TAU*freq*(t-.019*(1-np.exp(-4.5*t)))
    metal = np.zeros_like(t)
    for ratio, gain in [(1,.81),(1.009,.23),(1.49,.43),(1.98,.40),(2.76,.3),
                        (3.27,.21),(4.36,.19),(5.81,.18),(7.12,.1),(9.36,.08)]:
        metal += gain*np.sin(p*ratio)*env(t,.006,.99/(1+.06*ratio*ratio))
    return metal + noise(t,2900,7900)*env(t,.004,.22)*.19 + .28*wood_noise(t)


def whoop(freq, length, lift):
    t = clock(length)
    u = t / length
    arc = np.interp(u, [0,.18,.47,.84,1], [.81,1,1+lift,.91,.74])
    p = TAU / RATE * np.cumsum(freq*arc*(1+.025*np.sin(16*TAU*t)))
    voice = np.sin(p)+.46*np.sin(2*p)+.15*np.sin(3*p)+.08*noise(t,800,3400)
    return voice*np.sin(np.pi*u)**1.4


def cue(name, seconds, hits, peak=.80):
    track = np.zeros_like(clock(seconds))
    for at, sound, gain in hits:
        add(track, at, sound, gain)
    save(name, room(track), peak)


if __name__ == "__main__":
    ROOT.mkdir(exist_ok=True)
    theme()
    waterfall()
    cue("joint", .24, [(0,wood(937),1),(.024,wood(723),.38)], .53)
    cue("probe", 1.55, [(0,drop(740),.77),(.045,drop(1090),.44),(.084,string(74),.9)])
    cue("grip", .62, [(0,wood(699),.51),(.114,drum(214),.87)])
    t = clock(1.25)
    spray = noise(t,540,4800) * env(t,.14,.29)
    cue("open", 2.80, [(0,drum(121),1),(.014,spray,1.25),(.145,drum(169),.7),(.32,gong(327),.55)])
    cue("call", 1.72, [(0,wood(823),.41),(.069,drum(147),.7),(.23,drum(192),.63),
                       (.39,string(69),1),(.50,string(74),.90)])
    cue("chatter", 1.15, [(0,whoop(534,.19,.18),.7),(.2,whoop(640,.13,.08),.6),
                           (.39,whoop(518,.26,.22),.53),(.52,whoop(820,.21,.13),.32)])
    cue("leap", 1.27, [(0,drum(175),.46),(.04,string(74),.76),(.12,string(78),.68),
                        (.23,string(81),.52),(.89,drum(126),.64)])
    cheers = []
    for i in range(5):
        pitch = rng.uniform(360,760)
        for j in range(3):
            start = i*.19 + .29*j + rng.uniform(.002,.081)
            cheers.append((start,whoop(pitch*(1+.067*j),rng.uniform(.13,.32),rng.uniform(.08,.31)),.43))
    cue("cheer", 2.03, cheers)
    cue("bow", 2.46, [(0,drum(168),.83),(.155,drum(143),.72),(.31,drum(165),.76),
                       (.465,drum(109),1),(.47,gong(288),.60),(.72,string(66),.86),
                       (.97,string(64),.74),(1.24,string(62),.80)])
    cue("seal", 2.58, [(0,wood(432),.63),(.013,drum(99),.78),
                        (.026,string(50),.83),(.08,gong(437),.23)])
