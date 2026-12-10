"""Compact the portable streaming graph without changing its quantization plan.

RVC exports repeat many Constant nodes and shape expressions. Keep one copy of
identical expressions and redirect their consumers. Learned weights, QDQ nodes,
random sources and the named decoder operations stay available to VocoderSplit.
"""
import argparse
from copy import copy
from pathlib import Path
from tempfile import NamedTemporaryFile
from zipfile import ZipFile

import onnx


_SHAPE_OPS = {
    'Add', 'Cast', 'Concat', 'ConstantOfShape', 'Div', 'Equal', 'Expand', 'Gather',
    'Mod', 'Mul', 'Pad', 'Reshape', 'Size', 'Slice', 'Squeeze', 'Sub', 'Transpose',
    'Unsqueeze', 'Where',
}


def compact_graph(model, preserve=()):
    """Merge repeated constant/shape expressions, retaining named outputs."""
    graph = model.graph
    # Nested graphs can also reference values from the surrounding graph.
    if any(a.type in (onnx.AttributeProto.GRAPH, onnx.AttributeProto.GRAPHS)
           for node in graph.node for a in node.attribute):
        return 0
    protected = set(preserve) | {v.name for v in graph.output}
    for annotation in graph.quantization_annotation:
        protected.add(annotation.tensor_name)
        protected.update(v.value for v in annotation.quant_parameter_tensor_names)
    shape_values = set()
    aliases = {}
    seen = {}
    retained = []
    for node in graph.node:
        for i, name in enumerate(node.input):
            node.input[i] = aliases.get(name, name)
        op = node.op_type
        eligible = (node.domain in ('', 'ai.onnx') and len(node.output) == 1
                    and (op in ('Constant', 'Shape') or
                         (op in _SHAPE_OPS and all(name in shape_values
                                                   for name in node.input if name))))
        if eligible:
            name = node.output[0]
            key = (node.domain, op, node.overload, tuple(node.input),
                   tuple(a.SerializeToString(deterministic=True)
                         for a in sorted(node.attribute, key=lambda attr: attr.name)))
            existing = seen.get(key)
            if existing is not None and name not in protected:
                aliases[name] = existing
                continue
            seen.setdefault(key, name)
            shape_values.add(name)
        retained.append(node)
    if aliases:
        del graph.node[:]
        graph.node.extend(retained)
        values = [v for v in graph.value_info if v.name not in aliases]
        del graph.value_info[:]
        graph.value_info.extend(values)
    return len(aliases)


def compact_kit(path):
    """Update an existing pthkit.zip using its calibration plans."""
    path = Path(path)
    with NamedTemporaryFile(dir=path.parent, suffix='.tmp', delete=False) as f:
        tmp = Path(f.name)
    try:
        with ZipFile(path) as src, ZipFile(tmp, 'w') as dst:
            for entry in src.infolist():
                data = src.read(entry)
                if entry.filename.endswith(('_f32.onnx', '_qdq.onnx')):
                    plan = entry.filename.rsplit('_', 1)[0] + '.plan'
                    acts = {line.split('\t')[1] for line in src.read(plan).decode().splitlines()
                            if line.startswith('A\t')}
                    model = onnx.ModelProto.FromString(data)
                    removed = compact_graph(model, acts)
                    data = model.SerializeToString()
                    print(f'{entry.filename}: {len(model.graph.node) + removed} -> {len(model.graph.node)} nodes')
                dst.writestr(copy(entry), data)
        tmp.replace(path)
    finally:
        tmp.unlink(missing_ok=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('kit', help='path to pthkit.zip')
    compact_kit(parser.parse_args().kit)
