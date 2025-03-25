package YoseUe_SATL

import chisel3._
import chisel3.util._
import chisel3.experimental._

class Sample(n_attr: Int, n_classes: Int, n_depths: Int, info_bit: Int, tree_bit: Int) extends Bundle{
    val features = Vec(n_attr, FixedPoint(32.W,16.BP))      // List of attributes/features of the sample
    val offset = UInt(info_bit.W)                           // Offset of the NOInst to fetch
    val shift = Bool()                                      // ! Da eliminare       
    val search_for_root = Bool()                            // A leaf has been chosen, now the sample looks for the next root
    val tree_to_exec = UInt(tree_bit.W)                     // Index of the tree to execute next (when a root is found or when looping back... ?)
    val scores = Vec(n_classes,FixedPoint(16.W,8.BP))       // Score of each class
    val weights = Vec(n_depths, FixedPoint(16.W,8.BP))      // Why are the wheights sent along with each sample?
    val dest = Bool()                                       // The sample can be sent to the voter
    val last = Bool()                                       // If true, this is the last input sample
    val clock_cycles = UInt(32.W)                           // Clock cycles a sample needs to go through the pipeline
}

// Root of the stamp
class RootInst(attr_bit: Int, info_bit: Int) extends Bundle{
    val threshold = FixedPoint(16.W,8.BP)
    val attr_id = UInt(attr_bit.W)
    val is_valid = Bool()
    val leftChildInfo = UInt(info_bit.W)        // Voted class
    val rightChildInfo = UInt(info_bit.W)       // Voted class
    val leftChildType = Bool()                  // If false, left child is a leaf node
    val rightChildType = Bool()                 // If false, right child is a leaf node
    val depth_indicator = UInt(3.W)
}

// Child of the stamp
class ChildInst(attr_bit: Int, info_bit: Int) extends Bundle{
    val threshold = FixedPoint(16.W,8.BP)
    val attr_id = UInt(attr_bit.W)
    val leftChildInfo = UInt(info_bit.W)        // Address of left child's NOInst in the next PE.
                                                // If the node is a leaf, it holds the voted class
    val rightChildInfo = UInt(info_bit.W)       // Address of right child's NOInst in the next PE.
                                                // If the node is a leaf, it holds the voted class
    val leftChildType = Bool()                  // If false, left child is a leaf node
    val rightChildType = Bool()                 // If false, right child is a leaf node
    val depth_indicator = UInt(3.W)
}

class AxiSample(best_width: Int) extends Bundle{
    val TDATA = Input(UInt((best_width).W))
    val TLAST = Input(Bool())
    val TREADY = Output(Bool())
    val TVALID = Input(Bool())
}