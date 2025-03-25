package YoseUe_SATL

import chisel3._
import chisel3.util._
import chisel3.experimental._
import spatial_templates.pe._

class VoterPE(id: ElemId, n_attr: Int, n_classes: Int, n_depths: Int, info_bit: Int, tree_bit: Int, n_ins: Int = 1) 
    extends PE(id) with WithFWConnection {
    val io = IO(new Bundle{
        val samples_in = Vec(n_ins,Flipped(Decoupled(new Sample(n_attr,n_classes,n_depths,info_bit,tree_bit))))
        val sample_out = Decoupled(new Sample(n_attr,n_classes,n_depths,info_bit,tree_bit))
    })

    val queues = VecInit(Seq.tabulate(n_ins)(i => Queue(io.samples_in(i), 48)))
    val valid = queues.map(_.valid).reduce(_ & _)

    // When all input queues are valid
    when(valid){
        io.sample_out.valid := true.B

        // Take some arguments of the output sample from the first input queue (as they will be the same for all inpunt queues)
        io.sample_out.bits.features := queues(0).bits.features
        io.sample_out.bits.weights := queues(0).bits.weights
        io.sample_out.bits.tree_to_exec := queues(0).bits.tree_to_exec
        io.sample_out.bits.shift := queues(0).bits.shift
        io.sample_out.bits.offset := queues(0).bits.offset
        io.sample_out.bits.dest := queues(0).bits.dest
        io.sample_out.bits.search_for_root := queues(0).bits.search_for_root
        io.sample_out.bits.last := queues(0).bits.last
        io.sample_out.bits.clock_cycles := queues(0).bits.clock_cycles

        // Sum the scores of each class of each input sample and save it to the output
        for(i <- 0 until n_classes){
            // ??? si potrebbe ottimizzare il critical path con un albero di somme al posto che somme in cascata?
            var sum = queues.map(_.bits.scores(i)).reduce(_ +& _)
            io.sample_out.bits.scores(i) := sum
        }
        
    }.otherwise{
        io.sample_out.valid := false.B
        io.sample_out.bits := DontCare
    }

    val queues_seq = Seq.tabulate(n_ins){j => (j, queues(j))}

    if (n_ins > 1){
        for(i <- 0 until n_ins){
            // If there's more than one path
            // Consume from a queue if sample_out is ready and all other queues are valid
            // ??? Why can't we just consume from all queues if all queues are valid and sample_out is ready? Why does a queue exclude itself?
            queues(i).ready := io.sample_out.ready & queues_seq.filter(x => x._1 != i).map(_._2.valid).reduce(_ & _)
        }
    }else{
        // If there's only one path
        // Consume from the queue if sample_out is ready
        queues(0).ready := io.sample_out.ready
    }
    
    // Connect sample_out to converter
    def linkToDest(backward_converter: BackwardConverter) {
        backward_converter.io.sample_in.bits.features := io.sample_out.bits.features
        backward_converter.io.sample_in.bits.weights := io.sample_out.bits.weights
        backward_converter.io.sample_in.bits.tree_to_exec := io.sample_out.bits.tree_to_exec
        backward_converter.io.sample_in.bits.shift := io.sample_out.bits.shift
        backward_converter.io.sample_in.bits.offset := io.sample_out.bits.offset
        backward_converter.io.sample_in.bits.scores := io.sample_out.bits.scores
        backward_converter.io.sample_in.bits.search_for_root := io.sample_out.bits.search_for_root
        backward_converter.io.sample_in.bits.dest := io.sample_out.bits.dest
        backward_converter.io.sample_in.bits.last := io.sample_out.bits.last
        backward_converter.io.sample_in.valid := io.sample_out.valid
        io.sample_out.ready := backward_converter.io.sample_in.ready
    }
}