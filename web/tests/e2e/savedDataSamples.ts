export interface SavedData {
  readonly writtenBy: string;
  readonly localStorage: Readonly<Record<string, string>>;
  readonly picture: { readonly base64: string; readonly type: string; readonly opacityPercent: number };
  readonly recording: {
    readonly id: string;
    readonly savedAtMs: number;
    readonly facts: readonly string[];
    readonly startMs: number;
    readonly endMs: number;
    readonly frames: readonly number[];
    readonly readings: ReadonlyArray<number | null>;
    readonly eventTimes: readonly number[];
    readonly eventTexts: readonly string[];
  };
}

const DECEMBER_2026: SavedData = {
  writtenBy: 'December 2026',
  localStorage: {
    'outdoor-ar.scene.scene_kept': `{
  "id": "scene_kept",
  "name": "Kept garden",
  "latitude": 52.3456700,
  "longitude": -4.7654300,
  "accuracyMeters": 4.00,
  "sceneNorthDeg": 0.000,
  "calibrationHeadingDeg": 0.000,
  "createdAtEpochMs": 1767225600000,
  "updatedAtEpochMs": 1767225660000,
  "objects": [
    {
      "objId": "obj_cube",
      "assetId": "METER_CUBE",
      "x": 0.0000,
      "y": -1.5000,
      "z": -4.0000,
      "yawDeg": 0.000,
      "scale": 1.000,
      "anchorKind": "GROUND_6DOF"
    },
    {
      "objId": "obj_bird",
      "assetId": "BIRD",
      "x": -1.0000,
      "y": 1.0000,
      "z": -6.0000,
      "yawDeg": 45.000,
      "scale": 1.000,
      "anchorKind": "SKY_DOME_3DOF"
    }
  ]
}
`,
    'outdoor-ar.lens': '70.25',
    'outdoor-ar.camera-match': 'v1 lens=64.25 clock=SHOWN delay=101.6',
    'outdoor-ar.install-dismissed': 'yes',
  },
  picture: {
    base64:
      'iVBORw0KGgoAAAANSUhEUgAAAEAAAAAgCAIAAAAt/+nTAAAAN0lEQVR42u3PQQkAAAgEsItz/VMYyww+hcEKLNO+FgEBAQEBAQEBAQEBAQEBAQEBAQEBAQGBqwVH+cB5rlzNGwAAAABJRU5ErkJggg==',
    type: 'image/png',
    opacityPercent: 40,
  },
  recording: {
    id: '1767225600000-frozen',
    savedAtMs: 1_767_225_600_000,
    facts: ['app', 'version', '0.1.0', 'app', 'commit', 'abc1234', 'browser', 'openedAs', 'browser tab'],
    startMs: 1_000,
    endMs: 1_100,
    frames: [
      ...[1_010, 1_005, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 16.5],
      ...[1_026, 1_021, 1, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 16],
      ...[1_042, 1_037, 1, 1, 0, 0, 0, 1, 0, 0, 0, 90, 2.5, 16],
    ],
    readings: [
      ...[1_005, 1_006, 0, 0, 10.25, 90, 0, null, null, null],
      ...[1_021, 1_022, 0, 1, 20, 90, 0, null, 200.5, 15],
      ...[1_037, 1_038, 90, 2, 1, 0, 0, 0, null, null],
    ],
    eventTimes: [1_050],
    eventTexts: ['button', 'new-scene'],
  },
};

export const WALK_EXPERIMENT_TURNED_ON_IN_DECEMBER_2026 = { key: 'outdoor-ar.walk-experiment', text: 'on' };

export const SAVED_DATA: readonly SavedData[] = [DECEMBER_2026];
