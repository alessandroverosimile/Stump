package YoseUe_SATL

import chisel3._
import chisel3.util._
import chisel3.experimental._
import spatial_templates.pe._
import spatial_templates.me._

/** This abstract class represents a Processing Element for a generic spatial
  * template
  */

class TreePE(id: ElemId, n_attr: Int, n_classes: Int, n_depths: Int, info_bit: Int, tree_bit: Int, attr_bit: Int, is_a_root: Boolean, n_loops: Int) 
  extends PE(id) with WithFWConnection {
    val io = IO(new Bundle{
        val sample_in = Flipped(Decoupled(new Sample(n_attr,n_classes,n_depths,info_bit,tree_bit)))
        val mem_root = Flipped(new BRAMLikeIO(64,13))
        val mem_left = Flipped(new BRAMLikeIO(64,13))
        val mem_right = Flipped(new BRAMLikeIO(64,13))
        val sample_out = Decoupled(new Sample(n_attr,n_classes,n_depths,info_bit,tree_bit))
    })

    val queue = Queue(io.sample_in, 2)

    // Connect memory interface read address to the offset of sample_in
    io.mem_root.enable_1 := true.B
    io.mem_root.addr_1 := queue.bits.offset
    io.mem_root.write_1 := false.B
    io.mem_root.dataIn_1 := 0.U
  
    io.mem_root.enable_2 := DontCare
    io.mem_root.addr_2 := DontCare
    io.mem_root.write_2 := DontCare
    io.mem_root.dataIn_2 := DontCare

    io.mem_left.enable_1 := true.B
    io.mem_left.addr_1 := queue.bits.offset
    io.mem_left.write_1 := false.B
    io.mem_left.dataIn_1 := 0.U
  
    io.mem_left.enable_2 := DontCare
    io.mem_left.addr_2 := DontCare
    io.mem_left.write_2 := DontCare
    io.mem_left.dataIn_2 := DontCare

    io.mem_right.enable_1 := true.B
    io.mem_right.addr_1 := queue.bits.offset
    io.mem_right.write_1 := false.B
    io.mem_right.dataIn_1 := 0.U
  
    io.mem_right.enable_2 := DontCare
    io.mem_right.addr_2 := DontCare
    io.mem_right.write_2 := DontCare
    io.mem_right.dataIn_2 := DontCare
    /*def connect_mem_to_offset(mem: BRAMLikeIO) {
      mem.enable_1 := true.B
      mem.addr_1 := queue.bits.offset
      mem.write_1 := false.B
      mem.dataIn_1 := 0.U
    
      mem.enable_2 := DontCare
      mem.addr_2 := DontCare
      mem.write_2 := DontCare
      mem.dataIn_2 := DontCare
    }

    connect_mem_to_offset(io.mem_root);
    connect_mem_to_offset(io.mem_left);
    connect_mem_to_offset(io.mem_right);*/

    //Decode Node instruction
    when(RegNext(queue.valid)){
      // Wait for data to be fetched
      val features_bits = RegNext(queue.bits.features)
      val scores_bits = RegNext(queue.bits.scores)
      val weights_bits = RegNext(queue.bits.weights)

      // Decode instructions
      val root_inst = io.mem_root.dataOut_1.asTypeOf(new RootInst(attr_bit, info_bit))
      val left_inst = io.mem_left.dataOut_1.asTypeOf(new ChildInst(attr_bit, info_bit))
      val right_inst = io.mem_right.dataOut_1.asTypeOf(new ChildInst(attr_bit, info_bit))

      /* Sembra che le istruzioni in BRAM siano codificate senza padding, quindi posso fare casting diretto
      val root_inst = Wire(new RootInst(attr_bit))
      val left_inst = Wire(new ChildInst(attr_bit, info_bit))
      val right_inst = Wire(new ChildInst(attr_bit, info_bit))

      // Decode root_inst
      root_inst.threshold :=  io.mem_root.dataOut_1(15, 0)
      root_inst.attr_id :=    io.mem_root.dataOut_1(16 + attr_bit - 1, 16)
      root_inst.valid :=      io.mem_root.dataOut_1(16 + attr_bit)

      // Decode left_inst
      left_inst.threshold :=        io.mem_left.dataOut_1(15, 0)
      left_inst.attr_id :=          io.mem_left.dataOut_1(16 + attr_bit - 1, 16)
      left_inst.leftChildInfo :=    io.mem_left.dataOut_1(16 + attr_bit + info_bit - 1, 16 + attr_bit)
      left_inst.rightChildInfo :=   io.mem_left.dataOut_1(16 + attr_bit + info_bit * 2 - 1, 16 + attr_bit + info_bit)
      left_inst.leftChildType :=    io.mem_left.dataOut_1(16 + attr_bit + info_bit * 2)
      left_inst.rightChildType :=   io.mem_left.dataOut_1(16 + attr_bit + info_bit * 2 + 1)
      left_inst.depth_indicator :=  io.mem_left.dataOut_1(16 + attr_bit + info_bit * 2 + 5, 16 + attr_bit + info_bit * 2 + 2)

      // Decode right_inst 
      right_inst.threshold :=        io.mem_right.dataOut_1(15, 0)
      right_inst.attr_id :=          io.mem_right.dataOut_1(16 + attr_bit - 1, 16)
      right_inst.leftChildInfo :=    io.mem_right.dataOut_1(16 + attr_bit + info_bit - 1, 16 + attr_bit)
      right_inst.rightChildInfo :=   io.mem_right.dataOut_1(16 + attr_bit + info_bit * 2 - 1, 16 + attr_bit + info_bit)
      right_inst.leftChildType :=    io.mem_right.dataOut_1(16 + attr_bit + info_bit * 2)
      right_inst.rightChildType :=   io.mem_right.dataOut_1(16 + attr_bit + info_bit * 2 + 1)
      right_inst.depth_indicator :=  io.mem_right.dataOut_1(16 + attr_bit + info_bit * 2 + 5, 16 + attr_bit + info_bit * 2 + 2)
      */

      // Make comparisons
      val root_cmp = features_bits(root_inst.attr_id) < root_inst.threshold.asFixedPoint(8.BP) 
      val left_cmp = features_bits(left_inst.attr_id) < left_inst.threshold.asFixedPoint(8.BP) 
      val right_cmp = features_bits(right_inst.attr_id) < right_inst.threshold.asFixedPoint(8.BP)

      val chosen_offset = Wire(UInt(info_bit.W))
      val chosen_type = Wire(Bool())
      // Check if the root node is not a leaf
      when (Mux(root_cmp, root_inst.leftChildType, root_inst.rightChildType)) {
        // Select wich child to follow based on the comparisons (is it faster to use 3 muxes?)
        val chosen_child = Mux(root_cmp, left_cmp, right_cmp) | (root_cmp << 1)
        val offsets = Wire(Vec(4, UInt(info_bit.W)))
        offsets(3) := left_inst.leftChildInfo
        offsets(2) := left_inst.rightChildInfo
        offsets(1) := right_inst.leftChildInfo
        offsets(0) := right_inst.rightChildInfo
        val types = Wire(Vec(4, Bool()))
        types(3) := left_inst.leftChildType
        types(2) := left_inst.rightChildType
        types(1) := right_inst.leftChildType
        types(0) := right_inst.rightChildType

        chosen_offset := offsets(chosen_child)
        chosen_type := types(chosen_child)
      } .otherwise {
        chosen_offset := Mux(root_cmp, root_inst.leftChildInfo, root_inst.rightChildInfo)
        chosen_type := false.B // It's a lead
      }

      // Set sample_out values that do not change
      io.sample_out.bits.features := features_bits
      io.sample_out.bits.weights := weights_bits
      io.sample_out.bits.tree_to_exec := RegNext(queue.bits.tree_to_exec)
      io.sample_out.bits.scores := scores_bits
      io.sample_out.valid := true.B
      io.sample_out.bits.clock_cycles := RegNext(queue.bits.clock_cycles)
      io.sample_out.bits.shift := false.B


      val is_valid = root_inst.is_valid
      val depth_indicator = left_inst.depth_indicator //depth indicator assumed to be 3 bits. If the number of weights changes, it is needed to change the end bit
      if (is_a_root){
        // If we reach a leaf, set offset to tree_to_exec, otherwise set offset to the chosen offset
        io.sample_out.bits.offset := Mux(!chosen_type,
          RegNext(queue.bits.tree_to_exec),
          chosen_offset
        )
        io.sample_out.bits.search_for_root := !chosen_type      // If we reached a leaf, set search_for_root

        // If we reached a leaf and the sample is valid, add to the score of the voted class the corresponding wheight
        for(i <- 0 until n_classes){
          io.sample_out.bits.scores(i) := scores_bits(i) +
            (Mux((!chosen_type & is_valid & i.U === chosen_offset),
              weights_bits(depth_indicator).asUInt(),
              0.U(16.W)
            )).asFixedPoint(8.BP)
        }
      }else{
        // If we have chosen a leaf node or the sample is searching for root, offset is set to tree_to_exec, otherwise the chosen offset is passed along
        io.sample_out.bits.offset := Mux(!chosen_type || RegNext(queue.bits.search_for_root),
          RegNext(queue.bits.tree_to_exec),
          chosen_offset
        )
        io.sample_out.bits.search_for_root := !chosen_type || RegNext(queue.bits.search_for_root) // If we chose a leaf or the sample is searching for root, set search_for_root

        // If we reached a leaf and the sample is valid and we are not searching for root, add to the score of the voted class the corresponding wheight
        for(i <- 0 until n_classes){
          io.sample_out.bits.scores(i) := scores_bits(i) +
            (Mux((!RegNext(queue.bits.search_for_root) & !chosen_type & is_valid & i.U === chosen_offset),
              weights_bits(depth_indicator).asUInt(),
              0.U(16.W)
            )).asFixedPoint(8.BP)
        }
      }

      io.sample_out.bits.dest := RegNext(queue.bits.tree_to_exec) === (n_loops-1).U   // If tree_to_exec is equal to n_loops - 1, we can pass the sample to the voter
      io.sample_out.bits.last := RegNext(queue.bits.last)
    }.otherwise{
      io.sample_out.bits := DontCare
      io.sample_out.valid := false.B
    }
    
    queue.ready := io.sample_out.ready

}

class TreePEwithBRAM(id: ElemId, n_attr: Int, n_classes: Int, n_depths: Int, info_bit: Int, tree_bit: Int, attr_bit: Int, is_a_root: Boolean, n_loops: Int) 
  extends PE(id) with WithFWConnection {
  val pe_io = IO(new Bundle{
        val sample_in = Flipped(Decoupled(new Sample(n_attr,n_classes,n_depths,info_bit,tree_bit)))
        val mem_root = Flipped(new BRAMLikeIO(64,13))
        val mem_left = Flipped(new BRAMLikeIO(64,13))
        val mem_right = Flipped(new BRAMLikeIO(64,13))
        val sample_out = Decoupled(new Sample(n_attr,n_classes,n_depths,info_bit,tree_bit))
  })
  
  val pe = Module(new TreePE(id,n_attr,n_classes,n_depths,info_bit,tree_bit,attr_bit,is_a_root, n_loops))

  pe_io <> pe.io

  def linkToDest(ic: LastInterconnectPE) {
    pe_io.sample_out <> ic.io.sample_in
  }

  def linkToDest(tree_pe: TreePEwithBRAM) {
    pe_io.sample_out <> tree_pe.pe_io.sample_in
  }
}