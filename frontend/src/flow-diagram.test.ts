import { describe, expect, it } from 'vitest'
import { buildFlowDiagram } from './flow-diagram'

describe('three-column flow diagram', () => {
  it('aggregates matching paths and conserves record weights across all three columns', () => {
    const repeated = { sourceIp: '10.0.0.1', destinationIp: '8.8.8.8', destinationPort: 443, protocol: 'TCP' }
    const diagram = buildFlowDiagram([
      repeated, repeated,
      { ...repeated, sourceIp: '10.0.0.2' },
      { ...repeated, destinationIp: '1.1.1.1', destinationPort: 53, protocol: 'UDP' },
    ])
    expect(diagram.total).toBe(4)
    expect(diagram.links).toHaveLength(3)
    expect(diagram.nodes).toHaveLength(6)
    for (const column of [0, 1, 2]) {
      expect(diagram.nodes.filter(node => node.column === column).reduce((sum, node) => sum + node.weight, 0)).toBe(4)
    }
    const doubled = diagram.links.find(link => link.count === 2)!
    const single = diagram.links.find(link => link.count === 1)!
    expect(doubled.width).toBeCloseTo(single.width * 2)
    for (const link of diagram.links) {
      expect(link.leftPath).not.toMatch(/NaN|Infinity/)
      expect(link.rightPath).not.toMatch(/NaN|Infinity/)
    }
    expect(diagram.nodes.every(node => node.y >= 0 && node.y + node.height <= diagram.height)).toBe(true)
  })

  it('keeps missing ports distinct from port zero and separates source and destination nodes', () => {
    const diagram = buildFlowDiagram([
      { sourceIp: '10.0.0.1', destinationIp: '10.0.0.1', protocol: null, destinationPort: null },
      { sourceIp: '10.0.0.1', destinationIp: '10.0.0.1', protocol: 'TCP', destinationPort: 0 },
    ])
    expect(diagram.nodes.filter(node => node.column === 1).map(node => node.label))
      .toEqual(expect.arrayContaining(['— / —', 'TCP / 0']))
    expect(new Set(diagram.nodes.map(node => node.id)).size).toBe(4)
    expect(diagram.links).toHaveLength(2)
    expect(buildFlowDiagram([])).toMatchObject({ total: 0, nodes: [], links: [] })
  })
})
