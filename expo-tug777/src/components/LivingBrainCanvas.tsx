import React, { useMemo } from 'react';
import { StyleSheet, View } from 'react-native';
import Svg, { Circle, Line } from 'react-native-svg';
import type { MultiTimeframeRegime } from '../core/types';

interface Props {
  regime: MultiTimeframeRegime;
  l2Imbalance: number;
  auditActive: boolean;
  size?: number;
}

const REGIME_COLOR: Record<MultiTimeframeRegime, string> = {
  TREND_UP: '#00E699',
  TREND_DOWN: '#FF4057',
  VOLATILE_EXPANSION: '#FFB300',
  LIQUIDITY_CHAOS: '#FF4057',
  RANGE_WIDE: '#389BFF',
  RANGE_CALM: '#00E5FF',
  WARMUP: '#00E5FF',
};

export function LivingBrainCanvas({ regime, l2Imbalance, auditActive, size = 190 }: Props) {
  const accent = REGIME_COLOR[regime];
  const { left, right } = useMemo(() => {
    const cx = size / 2;
    const cy = size / 2;
    const r = size * 0.38;
    const skew = Math.max(-1, Math.min(1, l2Imbalance)) * 0.12 * r;
    const lPts: Array<{ x: number; y: number }> = [];
    const rPts: Array<{ x: number; y: number }> = [];
    for (let i = 0; i < 7; i++) {
      const a = Math.PI * 0.58 + i * ((Math.PI * 0.84) / 6);
      lPts.push({ x: cx + Math.cos(a) * r * 0.68 - r * 0.1, y: cy + Math.sin(a) * r * 0.8 });
      rPts.push({ x: cx - Math.cos(a) * r * 0.68 + r * 0.1 + skew, y: cy + Math.sin(a) * r * 0.8 });
    }
    return { left: lPts, right: rPts };
  }, [size, l2Imbalance]);

  const c = size / 2;
  const r = size * 0.42;

  return (
    <View style={[styles.wrap, { width: size, height: size }]}>
      <Svg width={size} height={size}>
        <Circle cx={c} cy={c} r={r} stroke={accent} strokeOpacity={auditActive ? 0.65 : 0.25} strokeWidth={1.5} fill="none" />
        <Circle cx={c} cy={c} r={r * 0.68} stroke="#00E5FF" strokeOpacity={0.18} strokeWidth={1} fill="none" />
        <Line x1={c - r * 1.05} y1={c} x2={c + r * 1.05} y2={c} stroke="#FFFFFF" strokeOpacity={0.08} strokeWidth={1} />
        <Line x1={c} y1={c - r * 1.05} x2={c} y2={c + r * 1.05} stroke="#FFFFFF" strokeOpacity={0.08} strokeWidth={1} />
        {left.map((lp, idx) => (
          <React.Fragment key={idx}>
            <Line x1={lp.x} y1={lp.y} x2={right[idx].x} y2={right[idx].y} stroke={accent} strokeOpacity={0.32} strokeWidth={1.2} />
            {idx < left.length - 1 && (
              <>
                <Line x1={lp.x} y1={lp.y} x2={left[idx + 1].x} y2={left[idx + 1].y} stroke="#00E5FF" strokeOpacity={0.45} strokeWidth={1.4} />
                <Line x1={right[idx].x} y1={right[idx].y} x2={right[idx + 1].x} y2={right[idx + 1].y} stroke={accent} strokeOpacity={0.45} strokeWidth={1.4} />
              </>
            )}
            <Circle cx={lp.x} cy={lp.y} r={3.6} fill="#00E5FF" />
            <Circle cx={right[idx].x} cy={right[idx].y} r={3.6} fill={accent} />
          </React.Fragment>
        ))}
        <Circle cx={c} cy={c} r={10} fill={accent} fillOpacity={0.28} />
        <Circle cx={c} cy={c} r={4.5} fill={accent} />
      </Svg>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { alignItems: 'center', justifyContent: 'center' },
});
