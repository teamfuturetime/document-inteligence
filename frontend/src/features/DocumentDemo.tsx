/// <reference types="vite/client" />
import { useState } from 'react';
import example from '../../../contracts/examples/fixture-view.json';
import image from '../../../data/fixtures/images/fixture_001.png';
import type { FieldId, FixtureView } from '../lib/api';
import { SamplePreview } from './FixtureViewer';

const demo = { ...example, image_url: image } as FixtureView;

export default function DocumentDemo() {
  const [active, setActive] = useState<FieldId>('full_name');
  return <SamplePreview view={demo} active={active} setActive={setActive} />;
}
