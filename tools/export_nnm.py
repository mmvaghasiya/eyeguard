"""Convert a float TFLite model into a tiny 'NNM1' format read by the app's pure-Java engine."""
import sys, struct, numpy as np, tflite

OPS = {  # my opcode ids
    'CONV_2D': 1, 'DEPTHWISE_CONV_2D': 2, 'ADD': 3, 'SUB': 4, 'MUL': 5, 'ABS': 6, 'RELU': 7,
    'PRELU': 8, 'PAD': 9, 'MAX_POOL_2D': 10, 'RESHAPE': 11, 'CONCATENATION': 12,
    'L2_NORMALIZATION': 13, 'RESIZE_BILINEAR': 14,
}
ACT = {0: 0, 1: 1, 3: 2}  # NONE, RELU, RELU6
NAMES = {v: k for k, v in tflite.BuiltinOperator.__dict__.items() if not k.startswith('_')}


def main(src, dst):
    buf = open(src, 'rb').read()
    m = tflite.Model.GetRootAsModel(buf, 0)
    g = m.Subgraphs(0)
    nt = g.TensorsLength()
    shapes, consts = [], {}
    for i in range(nt):
        t = g.Tensors(i)
        shapes.append([int(x) for x in t.ShapeAsNumpy()] if t.ShapeLength() else [])
        b = m.Buffers(t.Buffer())
        if b is not None and b.DataLength() > 0:
            raw = b.DataAsNumpy().tobytes()
            dt = {0: np.float32, 1: np.float16, 2: np.int32}[t.Type()]
            consts[i] = np.frombuffer(raw, dtype=dt).reshape(shapes[i] or [-1])
    ops = []
    for k in range(g.OperatorsLength()):
        op = g.Operators(k)
        code = m.OperatorCodes(op.OpcodeIndex())
        name = NAMES[max(code.BuiltinCode(), code.DeprecatedBuiltinCode())]
        ins = [int(x) for x in op.InputsAsNumpy()]
        outs = [int(x) for x in op.OutputsAsNumpy()]
        o = op.BuiltinOptions()
        if name == 'DEQUANTIZE':
            assert ins[0] in consts
            consts[outs[0]] = consts[ins[0]].astype(np.float32)
            continue
        params = []
        if name in ('CONV_2D', 'DEPTHWISE_CONV_2D'):
            opt = (tflite.Conv2DOptions if name == 'CONV_2D' else tflite.DepthwiseConv2DOptions)()
            opt.Init(o.Bytes, o.Pos)
            params = [opt.Padding(), opt.StrideW(), opt.StrideH(), ACT[opt.FusedActivationFunction()],
                      opt.DilationWFactor(), opt.DilationHFactor()]
            if len(ins) < 3 or ins[2] < 0:
                ins = ins[:2] + [-1]
        elif name in ('ADD', 'SUB', 'MUL'):
            act = 0
            if o is not None:
                opt = {'ADD': tflite.AddOptions, 'SUB': tflite.SubOptions, 'MUL': tflite.MulOptions}[name]()
                opt.Init(o.Bytes, o.Pos)
                act = ACT[opt.FusedActivationFunction()]
            params = [act]
        elif name == 'MAX_POOL_2D':
            opt = tflite.Pool2DOptions(); opt.Init(o.Bytes, o.Pos)
            params = [opt.Padding(), opt.StrideW(), opt.StrideH(), opt.FilterWidth(), opt.FilterHeight(),
                      ACT[opt.FusedActivationFunction()]]
        elif name == 'PAD':
            p = consts[ins[1]].reshape(-1).astype(int).tolist()
            params = p
            ins = ins[:1]
        elif name == 'RESHAPE':
            ins = ins[:1]
        elif name == 'CONCATENATION':
            opt = tflite.ConcatenationOptions(); opt.Init(o.Bytes, o.Pos)
            ax = opt.Axis()
            if ax < 0:
                ax += len(shapes[outs[0]])
            params = [ax, ACT[opt.FusedActivationFunction()]]
        elif name == 'L2_NORMALIZATION':
            params = []
        elif name == 'RESIZE_BILINEAR':
            opt = tflite.ResizeBilinearOptions(); opt.Init(o.Bytes, o.Pos)
            params = [int(opt.AlignCorners()), int(opt.HalfPixelCenters())]
            ins = ins[:1]
        elif name in ('ABS', 'RELU', 'PRELU'):
            params = []
        else:
            raise SystemExit('unsupported op ' + name)
        ops.append((OPS[name], ins, outs, params))

    out = bytearray(b'NNM1')
    w = lambda fmt, *a: out.extend(struct.pack('<' + fmt, *a))
    w('i', nt)
    for i in range(nt):
        s = shapes[i]
        w('i', len(s)); [w('i', d) for d in s]
        if i in consts and consts[i].dtype != np.int32:
            d = consts[i].astype('<f4').reshape(-1)
            w('bi', 1, d.size); out.extend(d.tobytes())
        else:
            w('b', 0)
    ins_ = [int(x) for x in g.InputsAsNumpy()]
    outs_ = [int(x) for x in g.OutputsAsNumpy()]
    w('i', len(ins_)); [w('i', x) for x in ins_]
    w('i', len(outs_)); [w('i', x) for x in outs_]
    w('i', len(ops))
    for c, i_, o_, p in ops:
        w('i', c)
        w('i', len(i_)); [w('i', x) for x in i_]
        w('i', len(o_)); [w('i', x) for x in o_]
        w('i', len(p)); [w('i', x) for x in p]
    open(dst, 'wb').write(out)
    print(dst, len(out), 'bytes', len(ops), 'ops')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
