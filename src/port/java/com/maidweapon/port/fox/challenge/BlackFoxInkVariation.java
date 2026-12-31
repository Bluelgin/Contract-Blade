package com.maidweapon.port.fox.challenge;

/** Art only: identical for two observers in a cell, stable across frames, different on each cast. */
final class BlackFoxInkVariation {
    private BlackFoxInkVariation() { }

    static long cell(int x,int z) {
        return mix(((long)x << 32) ^ (z & 0xffffffffL) ^ 0x264dae67a81faf4cL);
    }

    static long cast(long cell,long start) { return mix(cell ^ mix(start)); }

    static double grain(long seed,int index) {
        return (mix(seed + index * 0x9e3779b97f4a7c15L) >>> 40) / 16777216.0;
    }

    /** Smooth corners so adjacent mesh samples share a crest, not a different dice roll. */
    static double tide(long seed,double x) {
        int i=(int)Math.floor(x);
        double t=x-i; t=t*t*(3-2*t);
        return grain(seed,i)*(1-t)+grain(seed,i+1)*t;
    }

    private static long mix(long x) {
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;
        x=(x^(x>>>27))*0x94d049bb133111ebL;
        return x^(x>>>31);
    }
}
