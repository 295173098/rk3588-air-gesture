# -*- coding: utf-8 -*-
"""Fit two static zoom cutoffs from labelled thumb/index distance-to-palm ratios."""
from __future__ import print_function

import argparse
import math


def ratio(wrist, middle_mcp, thumb_tip, index_tip):
    def distance(a, b):
        return math.hypot(a[0] - b[0], a[1] - b[1])
    return distance(thumb_tip, index_tip) / distance(wrist, middle_mcp)


# Approximate 2D annotations of the two reference poses (810 x 1440).
# Replace these seed samples with ratios measured on the board for local calibration.
OPEN = ratio((645, 980), (447, 628), (195, 978), (337, 409))
PINCH = ratio((595, 963), (439, 641), (255, 734), (258, 703))


def median(values):
    ordered = sorted(values)
    n = len(ordered)
    return (ordered[(n - 1) // 2] + ordered[n // 2]) / 2.0


def fit(open_samples, pinch_samples):
    if not open_samples or not pinch_samples or not all(
            0 <= v < float('inf') for v in open_samples + pinch_samples):
        raise ValueError("Both labels need finite, non-negative ratios.")
    opened, closed = median(open_samples), median(pinch_samples)
    if max(pinch_samples) >= min(open_samples):
        raise ValueError("Overlapping samples. Check labels and landmark quality.")
    # Keep the middle half of the distance between class medians neutral.
    # Limit contact tolerance to 0.30 palm lengths to avoid loose, curled fingers.
    margin = (opened - closed) / 4.0
    open_min = round((opened - margin) * 20) / 20.0
    pinch_max = min(0.30, round((closed + margin) * 20) / 20.0)
    if not (closed <= pinch_max < open_min <= opened and pinch_max > 0):
        raise ValueError("No safe gap. Use tighter contact and a wider thumb opening.")
    return open_min, pinch_max


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--open', nargs='+', type=float)
    parser.add_argument('--pinch', nargs='+', type=float)
    args = parser.parse_args()
    if (args.open is None) != (args.pinch is None):
        parser.error('Supply both --open and --pinch or omit both for reference poses.')
    try:
        high, low = fit(args.open or [OPEN], args.pinch or [PINCH])
    except ValueError as exc:
        parser.error(str(exc))
    print("ZOOM_OPEN_MIN_RATIO = %.2ff" % high)
    print("ZOOM_PINCH_MAX_RATIO = %.2ff" % low)
