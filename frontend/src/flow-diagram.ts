import type { MicrosegmentationFlow } from './api'

export type FlowConnection = Pick<MicrosegmentationFlow, 'sourceIp' | 'destinationIp' | 'destinationPort' | 'protocol'>

export interface FlowNode {
  id: string
  label: string
  column: 0 | 1 | 2
  weight: number
  x: number
  y: number
  height: number
}

export interface FlowLink {
  id: string
  label: string
  count: number
  width: number
  leftPath: string
  rightPath: string
}

export interface FlowDiagramData {
  width: number
  height: number
  total: number
  nodes: FlowNode[]
  links: FlowLink[]
}

const nodeWidth = 12
const positions: readonly [number, number, number] = [180, 420, 650]

function ribbon(x1: number, y1: number, x2: number, y2: number, width: number): string {
  const middle = (x1 + x2) / 2
  return `M ${x1} ${y1} C ${middle} ${y1}, ${middle} ${y2}, ${x2} ${y2} L ${x2} ${y2 + width} C ${middle} ${y2 + width}, ${middle} ${y1 + width}, ${x1} ${y1 + width} Z`
}

/** 按真实记录条数汇总三列路径；不使用当前表格页或伪造流量字节。 */
export function buildFlowDiagram(records: readonly FlowConnection[]): FlowDiagramData {
  const groups = new Map<string, { id: string; source: string; port: string; destination: string; label: string; count: number }>()
  const nodes = new Map<string, FlowNode>()
  function addNode(id: string, label: string, column: 0 | 1 | 2) {
    const node = nodes.get(id)
    if (node) node.weight++
    else nodes.set(id, { id, label, column, weight: 1, x: positions[column], y: 0, height: 0 })
  }
  records.forEach(record => {
    const source = JSON.stringify([0, record.sourceIp])
    const port = JSON.stringify([1, record.protocol, record.destinationPort])
    const destination = JSON.stringify([2, record.destinationIp])
    const portLabel = `${record.protocol ?? '—'} / ${record.destinationPort ?? '—'}`
    addNode(source, record.sourceIp, 0)
    addNode(port, portLabel, 1)
    addNode(destination, record.destinationIp, 2)
    const id = JSON.stringify([source, port, destination])
    const group = groups.get(id)
    if (group) group.count++
    else groups.set(id, { id, source, port, destination, label: `${record.sourceIp} → ${portLabel} → ${record.destinationIp}`, count: 1 })
  })
  if (!records.length) return { width: 860, height: 340, total: 0, nodes: [], links: [] }

  const columns = ([0, 1, 2] as const).map(column => Array.from(nodes.values())
    .filter(node => node.column === column)
    .sort((left, right) => right.weight - left.weight || left.label.localeCompare(right.label)))
  const maxNodes = Math.max(...columns.map(column => column.length))
  const gap = 24
  const innerHeight = Math.max(260, maxNodes * 24 + (maxNodes - 1) * gap)
  const scale = (innerHeight - (maxNodes - 1) * gap) / records.length
  columns.forEach(column => {
    let y = 60 + (innerHeight - records.length * scale - (column.length - 1) * gap) / 2
    column.forEach(node => {
      node.y = y
      node.height = node.weight * scale
      y += node.height + gap
    })
  })

  const offsets = new Map<string, number>()
  function take(node: FlowNode, width: number) {
    const offset = offsets.get(node.id) ?? 0
    offsets.set(node.id, offset + width)
    return node.y + offset
  }
  const links = Array.from(groups.values()).sort((left, right) => left.id.localeCompare(right.id)).map(group => {
    const source = nodes.get(group.source)
    const port = nodes.get(group.port)
    const destination = nodes.get(group.destination)
    if (!source || !port || !destination) throw new Error('流向图节点与路径不一致。')
    const width = group.count * scale
    const sourceY = take(source, width)
    // 中间节点的两侧共用同一垂直区间，保留每条路径的源和目的对应关系。
    const portY = take(port, width)
    const destinationY = take(destination, width)
    return {
      id: group.id, label: group.label, count: group.count, width,
      leftPath: ribbon(source.x + nodeWidth, sourceY, port.x, portY, width),
      rightPath: ribbon(port.x + nodeWidth, portY, destination.x, destinationY, width),
    }
  })
  return { width: 860, height: innerHeight + 90, total: records.length, nodes: Array.from(nodes.values()), links }
}
