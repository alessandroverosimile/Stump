package YoseUe_SATL

import chisel3._
import chiseltest._
import org.scalatest.freespec.AnyFreeSpec
import scala.math._
import java.io.PrintWriter
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import dataclass.data
import java.nio.charset.StandardCharsets
import scala.io.Source
import chisel3.experimental.FixedPoint
import chisel3.experimental.BundleLiterals._
import chisel3.experimental.VecLiterals._

/*
 * Structure of the testbench:
 * - CircParams: holds all parameters that describe a circuit and generates the chisel module to be tested
 * - load_instructions_to_brams: used in tests to load instructions to BRAMs
 * - print_sample: prints a sample
 * - gen_input_sample: generate an input sample based on the passed fields
 * - test_circuit: tests a circuit with sepcified parameters, instructions and input samples against expected classes
 */

class CircParams(
  val n_trees: Int,
  val max_depth: Int,
  val min_depth: Int,
  val n_attr: Int,
  val n_classes: Int,
  val info_bit: Int,
  val tree_bit: Int,
  val n_paths: Int
) {
  val n_depths = max_depth - min_depth + 1
  // val n_depths_half = (max_depth - min_depth) / 2 + 1
  val attr_bit = (log(n_attr)/log(2)-0.00001).toInt + 1
  val compensation = if (((n_classes + n_depths)%2) == 0) 16 else 0
  val best_width = n_attr*32 + (n_classes + n_depths)*16 + 48 + compensation
  val bram_size = 36*1024
  val instruction_per_bram = (bram_size/64).toInt //64 is the Node Instruction size, fixed to 64. It should not change but, if It will happen, remember to change the value here
  val max_trees_per_set = n_depths*(instruction_per_bram/(math.pow(2,max_depth-1))).toInt
  var set_of_pes = 1 //math.ceil(n_trees/(max_trees_per_set.toFloat))
  var structure_list = List.empty[List[Int]]

  // Generate structure
  if (set_of_pes >= n_paths){
    val n_loops = math.ceil(n_trees/(set_of_pes.toFloat)).toInt
    var remaining_paths = n_paths
    println("structure_list case 1")
    while (remaining_paths != 0){
      val sets = math.ceil(set_of_pes/remaining_paths).toInt
      structure_list = structure_list :+ List(sets*max_depth,n_loops)
      set_of_pes = set_of_pes - sets
      remaining_paths = remaining_paths - 1
    }
  }else{
    val n_loops = math.ceil(n_trees/(n_paths.toFloat)).toInt
    println("structure_list case 2")
    for (i <- 0 until n_paths){
      structure_list = structure_list :+ List(max_depth,n_loops)
    }
  }

  println(s"Structure list: ${structure_list}")

  def gen_circuit() : TreePEsWrapper = {
    new TreePEsWrapper(max_depth, n_attr, n_classes, n_depths, info_bit, tree_bit, attr_bit, structure_list, best_width)
  }
}

class TreePEsWrapperTester extends AnyFreeSpec with ChiselScalatestTester {
  def load_instructions_to_brams(c: TreePEsWrapper, bram_group: Int, inst_root: Seq[RootInst], inst_left: Seq[ChildInst], inst_right: Seq[ChildInst]) {
    assert(inst_root.size == inst_left.size, "inst_root, inst_left and inst_right must have the same size")
    assert(inst_root.size == inst_right.size, "inst_root, inst_left and inst_right must have the same size")
    for (i <- 0 until inst_root.size) {
      c.brams_io(bram_group * 3 + 0).bram_we_a.poke(15.U)
      c.brams_io(bram_group * 3 + 0).bram_addr_a.poke(i.U)
      c.brams_io(bram_group * 3 + 0).bram_wrdata_a.poke(inst_root(i).litValue.U)
      c.clock.step()

      c.brams_io(bram_group * 3 + 1).bram_we_a.poke(15.U)
      c.brams_io(bram_group * 3 + 1).bram_addr_a.poke(i.U)
      c.brams_io(bram_group * 3 + 1).bram_wrdata_a.poke(inst_left(i).litValue.U)
      c.clock.step()

      c.brams_io(bram_group * 3 + 2).bram_we_a.poke(15.U)
      c.brams_io(bram_group * 3 + 2).bram_addr_a.poke(i.U)
      c.brams_io(bram_group * 3 + 2).bram_wrdata_a.poke(inst_right(i).litValue.U)
      c.clock.step()
    }
  }

  def print_sample(data: UInt, p: CircParams) {
    println(s"TDATA:\t\t${data.litValue}")
    
    print("FEATURES:\t")
    for (i <- 0 until p.n_attr){
        val feature = data((i+1)*32-1,i*32).litValue
        val fixedPointValue: Double = (feature >> 16).toDouble + ((feature & BigInt("FFFF", 16)).toDouble) / pow(2, 16)
        print(s"${fixedPointValue}\t")
    }
    println()
    
    print("SCORES:\t\t")
    for (i <- 0 until p.n_classes){
      val score = data(p.n_attr*32+48+(i+1)*16-1,p.n_attr*32+48+i*16).litValue
      val fixedPointValue: Double = (score >> 8).toDouble + ((score & BigInt("FF", 16)).toDouble) / pow(2, 8)
      print(s"${fixedPointValue}\t")
    }
    println()
    
    print("WEIGHTS:\t")
    for (i <- 0 until p.n_depths){
      val weight = data(p.n_attr*32+48+p.n_classes*16+(i+1)*16-1, p.n_attr*32+48+p.n_classes*16+i*16).litValue
      val fixedPointValue: Double = (weight >> 8).toDouble + ((weight & BigInt("FF", 16)).toDouble) / pow(2, 8)
      print(s"${fixedPointValue}\t")
    }
    println("\n")

    println("SHIFT\tOFFSET\tTREE_TO_EXEC\tSFR\tTIMER")
    print(s"${data(p.n_attr*32+23, p.n_attr*32+16).litValue}\t")
    print(s"${data(p.n_attr*32+15, p.n_attr*32).litValue}\t")
    print(s"${data(p.n_attr*32+39, p.n_attr*32+32).litValue}\t\t")
    print(s"${data(p.n_attr*32+31, p.n_attr*32+24).litValue}\t")
    print(s"${data(p.n_attr*32+48+p.n_classes*16+31, p.n_attr*32+48+p.n_classes*16).litValue}")
    println("\n")
  }

  def gen_input_sample(features: Seq[Double], offset: Int, tree_to_exec: Int, scores: Seq[Double], weights: Seq[Double], p: CircParams) : UInt = {
    var tmp = BigInt("0", 2)
    for ((f, i) <- (features zip (0 until features.size))){
        tmp |= (f.F(32.W, 16.BP).litValue << (i * 32))
    }

    tmp |= (offset.U.litValue << (features.size * 32))
    tmp |= (tree_to_exec.U.litValue << (features.size * 32 + 32))

    for ((s, i) <- (scores zip (0 until scores.size))){
        tmp |= (s.F(16.W, 8.BP).litValue << (features.size * 32 + 48 + i * 16))
    }

    for ((w, i) <- (weights zip (0 until weights.size))){
        tmp |= (w.F(16.W, 8.BP).litValue << (features.size * 32 + 48 + scores.size * 16 + i * 16))
    }

    val out = tmp
    return out.U(p.best_width.W)
    // return out.U(384.W)
  }

  def test_circuit(p: CircParams, input: Seq[UInt], inst_root: Seq[Seq[RootInst]], inst_left: Seq[Seq[ChildInst]], inst_right: Seq[Seq[ChildInst]], expected_classes: Seq[Int]) {
    test(p.gen_circuit()) { c =>
      c.clock.setTimeout(20000)

      // Load instructions in BRAMs
      for (i <- 0 until inst_root.size) {
        load_instructions_to_brams(c, i, inst_root(i), inst_left(i), inst_right(i))
      }

      // Feed samples to the circuit
      val n_samples = input.size
      val idle = 1
      val timeout = idle + 4000
      for(i <- 0 until n_samples){
        if (i%2==0){
          c.wrapper_io.sample_in.TVALID.poke(true.B)
        }else{
          c.wrapper_io.sample_in.TVALID.poke(true.B)
        }

        // print_sample(input(i), p)
        
        c.wrapper_io.sample_in.TDATA.poke(input(i))
          
        if (i==(n_samples-1)){
          c.wrapper_io.sample_in.TLAST.poke(true.B)
        }else{
          c.wrapper_io.sample_in.TLAST.poke(false.B)
        }
        c.wrapper_io.sample_out.TREADY.poke(false.B)

        c.clock.step()
      }

      // Spend #idle cycles doing waiting
      for(i <- 0 until idle){
        c.wrapper_io.sample_in.TVALID.poke(false.B)
        c.wrapper_io.sample_in.TLAST.poke(false.B)
        c.wrapper_io.sample_out.TREADY.poke(false.B)
        c.clock.step()
      }

      // Wait for all samples to leave the cycle
      var counter = 0
      var counter2 = 0
      var throughput_c = 0
      var counting = false
      var first_cycle = 0
      var last_cycle = 0
      while((counter < n_samples) && (counter2 < timeout)){
        c.wrapper_io.sample_in.TVALID.poke(false.B)
        c.wrapper_io.sample_out.TREADY.poke(true.B)
        //print(counter,counter2)
        counter2 = counter2 + 1
        if(c.wrapper_io.sample_out.TVALID.peek().litValue == 1){
          counting = true
          counter = counter + 1
          val data = c.wrapper_io.sample_out.TDATA.peek()
          
          // Check the most voted class
          print_sample(data, p)
          val score = data(p.n_attr*32+48+16-1, p.n_attr*32+48).litValue
          var max_score: Double = (score >> 8).toDouble + ((score & BigInt("FF", 16)).toDouble) / pow(2, 8)
          var max_score_i: Int = 0
          for (i <- 1 until p.n_classes){
            val score = data(p.n_attr*32+48+(i+1)*16-1, p.n_attr*32+48+i*16).litValue
            val fixedPointValue: Double = (score >> 8).toDouble + ((score & BigInt("FF", 16)).toDouble) / pow(2, 8)

            if (fixedPointValue > max_score) {
              max_score = fixedPointValue
              max_score_i = i
            }
          }
          assert(max_score_i == expected_classes(counter - 1), s"-> Most voted class for sample ${counter - 1} was ${max_score_i} instead of ${expected_classes(counter - 1)}")    // Check the expected value

          // Update cycle counter
          if(first_cycle == 0){
            first_cycle = data(p.n_attr * 32 + 48 + p.n_classes * 16 + 31, p.n_attr * 32 + 48 + p.n_classes * 16).litValue.toInt
          }
          last_cycle = data(p.n_attr * 32 + 48 + p.n_classes * 16 + 31, p.n_attr * 32 + 48 + p.n_classes * 16).litValue.toInt
          println(first_cycle, last_cycle)
        }
        c.clock.step()
        if(counting)
          throughput_c += 1
      }

      print("Cycles looped: " + counter2 +"\n")
      print("Samples received:" + counter+"\n")
      //print("Throughput:" + n_samples/(last_cycle - first_cycle) +"\n")
      print("First-Last:" + throughput_c +"\n")
    }
  }
  
  // Tests begin here
  "Architecture with a single PE and a single tree on a single path" in {
    // Define circuit parameters
    val circ_params = new CircParams(
      n_trees = 1,
      max_depth = 2,
      min_depth = 2,
      n_attr = 5,
      n_classes = 6,
      info_bit = 10,
      tree_bit = 8,
      n_paths = 1
    )

    // Define instructions
    val inst_root = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> -1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )

    // Test each possibility: [5, 0], [0, 5], [0, 0], [5, 5]
    val input_samples = Seq(
      gen_input_sample(Seq(0.0, 0.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0), circ_params),
      gen_input_sample(Seq(0.0, 5.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0), circ_params)
    )

    val expected_classes = Seq(0, 1, 3, 3)

    test_circuit(circ_params, input_samples, Seq(inst_root), Seq(inst_left), Seq(inst_right), expected_classes)
  }

  "Architecture with two PEs and a single tree on a single path" in {
    // Define circuit parameters
    val circ_params = new CircParams(
      n_trees = 1,
      max_depth = 4,
      min_depth = 2,
      n_attr = 4,
      n_classes = 10,
      info_bit = 10,
      tree_bit = 8,
      n_paths = 1
    )

    // Define instructions for PE0
    val inst_root0 = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left0 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right0 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )

    // Define instructions for PE1
    val inst_root1 = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left1 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )
    val inst_right1 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )

    val input_samples = Seq(
      gen_input_sample(Seq(0.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),
      gen_input_sample(Seq(0.0, 5.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),

      gen_input_sample(Seq(5.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 0.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 5.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 5.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),

      gen_input_sample(Seq(5.0, 5.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 0.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 5.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 5.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 5.0), circ_params),
    )

    val expected_classes = Seq(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)

    test_circuit(circ_params, input_samples, Seq(inst_root0, inst_root1), Seq(inst_left0, inst_left1), Seq(inst_right0, inst_right1), expected_classes)
  }

  "Architecture with two PEs and two trees on a single path" in {
    // Define circuit parameters
    val circ_params = new CircParams(
      n_trees = 2,
      max_depth = 4,
      min_depth = 2,
      n_attr = 4,
      n_classes = 10,
      info_bit = 10,
      tree_bit = 8,
      n_paths = 1
    )

    // Define instructions for PE0
    val inst_root0 = Seq(
      // Tree 0
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),

      // Tree 1
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left0 = Seq(
      // Tree 0
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U),

      // Tree 1
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 2.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right0 = Seq(
      // Tree 0
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),

      // Tree 1
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 1.U, _.rightChildInfo -> 0.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )

    // Define instructions for PE1
    val inst_root1 = Seq(
      // Tree 0
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left1 = Seq(
      // Tree 0
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )
    val inst_right1 = Seq(
      // Tree 0
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )

    val input_samples = Seq(
      gen_input_sample(Seq(0.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(0.0, 5.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),

      gen_input_sample(Seq(5.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 0.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 5.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 5.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),

      gen_input_sample(Seq(5.0, 5.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 0.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 5.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 5.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
    )

    val expected_classes = Seq(0, 1, 1, 1, 1, 1, 0, 0, 0, 0)

    test_circuit(circ_params, input_samples, Seq(inst_root0, inst_root1), Seq(inst_left0, inst_left1), Seq(inst_right0, inst_right1), expected_classes)
  }

  "Architecture with two paths, one with two PEs, the other with one" in {
    // Define circuit parameters
    val circ_params = new CircParams(
      n_trees = 2,
      max_depth = 4,
      min_depth = 2,
      n_attr = 4,
      n_classes = 10,
      info_bit = 10,
      tree_bit = 8,
      n_paths = 2
    )

    // Define instructions for PE0
    val inst_root0 = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
    )
    val inst_left0 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U),
    )
    val inst_right0 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
    )

    // Define instructions for PE1
    val inst_root1 = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left1 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )
    val inst_right1 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )

    // Define instructions for PE2
    val inst_root2 = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left2 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 2.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right2 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 1.U, _.rightChildInfo -> 0.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )

    // Define instructions for PE3
    val inst_root3 = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> false.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left3 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 2.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right3 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 1.U, _.rightChildInfo -> 0.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )

    val input_samples = Seq(
      gen_input_sample(Seq(0.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(0.0, 5.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),

      gen_input_sample(Seq(5.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 0.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 5.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 5.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),

      gen_input_sample(Seq(5.0, 5.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 0.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 5.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 5.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0), circ_params),
    )

    val expected_classes = Seq(0, 1, 1, 1, 1, 1, 0, 0, 0, 0)

    test_circuit(circ_params, input_samples, Seq(inst_root0, inst_root1, inst_root2, inst_root3), Seq(inst_left0, inst_left1, inst_left2, inst_left3), Seq(inst_right0, inst_right1, inst_right2, inst_right3), expected_classes)
  }

  "Tree with leaves on both even and odd nodes" in {
    // Define circuit parameters
    val circ_params = new CircParams(
      n_trees = 1,
      max_depth = 3,
      min_depth = 1,
      n_attr = 3,
      n_classes = 4,
      info_bit = 10,
      tree_bit = 8,
      n_paths = 1
    )

    // Define instructions for PE0
    val inst_root0 = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> false.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
    )
    val inst_left0 = Seq(
      // Don't care
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U),
    )
    val inst_right0 = Seq(
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 1.U, _.rightChildInfo -> 0.U, _.leftChildType -> false.B, _.rightChildType -> true.B, _.depth_indicator -> 1.U),
    )

    // Define instructions for PE1
    val inst_root1 = Seq(
      (new RootInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 2.U),
    )
    val inst_left1 = Seq(
      // Don't care
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
    )
    val inst_right1 = Seq(
      // Don't care
      (new ChildInst(circ_params.attr_bit, circ_params.info_bit)).Lit(_.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 3.U),
    )

    val input_samples = Seq(
      gen_input_sample(Seq(0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq(0.0, 5.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0), circ_params),

      gen_input_sample(Seq(5.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0), circ_params),

      gen_input_sample(Seq(5.0, 5.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 5.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0), circ_params),
    )

    val expected_classes = Seq(0, 0, 1, 1, 2, 3)

    test_circuit(circ_params, input_samples, Seq(inst_root0, inst_root1), Seq(inst_left0, inst_left1), Seq(inst_right0, inst_right1), expected_classes)
  }
}