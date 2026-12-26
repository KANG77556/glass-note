"""모델의 가중치를 반정밀도로 저장해 크기를 절반으로 줄인다. 계산할 때는 다시 32비트로 펼친다."""
import onnx, numpy as np, sys
from onnx import numpy_helper as h, helper, TensorProto as T
m=onnx.load(sys.argv[1]); g=m.graph; new=[]
def conv(name,a):
    t=h.from_array(a.astype(np.float16),name+'_h'); g.initializer.append(t)
    new.append(helper.make_node('Cast',[name+'_h'],[name],to=T.FLOAT))
for t in list(g.initializer):
    a=h.to_array(t)
    if a.dtype==np.float32 and a.size>64 and np.abs(a).max()<6e4: g.initializer.remove(t); conv(t.name,a)
for n in list(g.node):
    if n.op_type=='Constant' and n.attribute[0].name=='value':
        a=h.to_array(n.attribute[0].t)
        if a.dtype==np.float32 and a.size>64 and np.abs(a).max()<6e4: g.node.remove(n); conv(n.output[0],a)
nodes=list(g.node); del g.node[:]; g.node.extend(new+nodes); onnx.checker.check_model(m); onnx.save(m,sys.argv[2])
