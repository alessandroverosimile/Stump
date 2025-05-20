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
  def load_instructions_to_brams(c: TreePEsWrapper, bram_group: Int, inst_lo: Seq[StumpInstLo], inst_hi: Seq[StumpInstHi]) {
    assert(inst_lo.size == inst_hi.size, "inst_lo[] and inst_hi[] must have the same size")
    for (i <- 0 until inst_lo.size) {
      c.brams_io(bram_group * 2 + 0).bram_we_a.poke(15.U)
      c.brams_io(bram_group * 2 + 0).bram_addr_a.poke(i.U)
      c.brams_io(bram_group * 2 + 0).bram_wrdata_a.poke(inst_lo(i).litValue.U)
      c.clock.step()

      c.brams_io(bram_group * 2 + 1).bram_we_a.poke(15.U)
      c.brams_io(bram_group * 2 + 1).bram_addr_a.poke(i.U)
      c.brams_io(bram_group * 2 + 1).bram_wrdata_a.poke(inst_hi(i).litValue.U)
      c.clock.step()
    }
  }

  def print_sample(data: UInt, p: CircParams) {
    // println(s"TDATA:\t\t${data.litValue}")
    
    // print("FEATURES:\t")
    // for (i <- 0 until p.n_attr){
    //     val feature = data((i+1)*32-1,i*32).litValue
    //     val fixedPointValue: Double = (feature >> 16).toDouble + ((feature & BigInt("FFFF", 16)).toDouble) / pow(2, 16)
    //     print(s"${fixedPointValue}\t")
    // }
    // println()
    
    print("SCORES:\t\t")
    for (i <- 0 until p.n_classes){
      val score = data(p.n_attr*32+48+(i+1)*16-1,p.n_attr*32+48+i*16).litValue
      val fixedPointValue: Double = (score >> 8).toDouble + ((score & BigInt("FF", 16)).toDouble) / pow(2, 8)
      print(s"${fixedPointValue}\t")
    }
    println()
    
    // print("WEIGHTS:\t")
    // for (i <- 0 until p.n_depths){
    //   val weight = data(p.n_attr*32+48+p.n_classes*16+(i+1)*16-1, p.n_attr*32+48+p.n_classes*16+i*16).litValue
    //   val fixedPointValue: Double = (weight >> 8).toDouble + ((weight & BigInt("FF", 16)).toDouble) / pow(2, 8)
    //   print(s"${fixedPointValue}\t")
    // }
    // println("\n")

    // println("SHIFT\tOFFSET\tTREE_TO_EXEC\tSFR\tTIMER")
    // print(s"${data(p.n_attr*32+23, p.n_attr*32+16).litValue}\t")
    // print(s"${data(p.n_attr*32+15, p.n_attr*32).litValue}\t")
    // print(s"${data(p.n_attr*32+39, p.n_attr*32+32).litValue}\t\t")
    // print(s"${data(p.n_attr*32+31, p.n_attr*32+24).litValue}\t")
    // print(s"${data(p.n_attr*32+48+p.n_classes*16+31, p.n_attr*32+48+p.n_classes*16).litValue}")
    // println("\n")
  }

  def gen_input_sample(features: Seq[Double], offset: Int, tree_to_exec: Int, scores: Seq[Double], weights: Seq[Double], p: CircParams) : UInt = {
    var tmp = BigInt("0", 2)
    for ((f, i) <- (features zip (0 until features.size))){
        tmp |= (f.F(32.W, 16.BP).apply(31, 0).litValue << (i * 32))
    }

    tmp |= (offset.U.litValue << (features.size * 32))
    tmp |= (tree_to_exec.U.litValue << (features.size * 32 + 32))

    for ((s, i) <- (scores zip (0 until scores.size))){
        tmp |= (s.F(16.W, 8.BP).apply(31, 0).litValue << (features.size * 32 + 48 + i * 16))
    }

    for ((w, i) <- (weights zip (0 until weights.size))){
        tmp |= (w.F(16.W, 8.BP).apply(31, 0).litValue << (features.size * 32 + 48 + scores.size * 16 + i * 16))
    }

    val out = tmp
    return out.U(p.best_width.W)
    // return out.U(384.W)
  }

  def test_circuit(p: CircParams, input: Seq[UInt], inst_lo: Seq[Seq[StumpInstLo]], inst_hi: Seq[Seq[StumpInstHi]], expected_classes: Seq[Int]) {
    test(p.gen_circuit()) { c =>
      c.clock.setTimeout(20000)

      // Load instructions in BRAMs
      for (i <- 0 until inst_lo.size) {
        load_instructions_to_brams(c, i, inst_lo(i), inst_hi(i))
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
  
  /*
   * Tests begin here
   */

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
    val inst_lo = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U,  _.root_leftChildType -> true.B, _.left_depth_indicator -> 0.U, _.left_rightChildInfo -> 1.U, _.left_threshold -> 1.0.F(16.W, 8.BP), _.is_valid -> true.B, _.root_depth_indicator -> 0.U, _.left_leftChildInfo -> 0.U, _.root_threshold -> 1.0.F(16.W, 8.BP))
    )
    val inst_hi = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.right_rightChildType -> false.B, _.right_leftChildType -> false.B, _.left_rightChildType -> false.B, _.right_attr_id -> 1.U, _.left_attr_id -> 1.U, _.left_leftChildType -> false.B, _.root_attr_id -> 0.U, _.right_rightChildInfo -> 3.U, _.root_rightChildType -> true.B, _.right_depth_indicator -> 0.U, _.right_leftChildInfo -> 2.U, _.right_threshold -> -1.0.F(16.W, 8.BP))
    )

    // Test each possibility: [5, 0], [0, 5], [0, 0], [5, 5]
    val input_samples = Seq(
      gen_input_sample(Seq(0.0, 0.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0), circ_params),
      gen_input_sample(Seq(0.0, 5.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0), circ_params),
      gen_input_sample(Seq(5.0, 0.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0), circ_params),
      gen_input_sample(Seq(5.0, 5.0, 0.0, 0.0, 0.0), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0), circ_params)
    )

    val expected_classes = Seq(0, 1, 3, 3)

    test_circuit(circ_params, input_samples, Seq(inst_lo), Seq(inst_hi), expected_classes)
  }

  /*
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
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left0 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right0 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )

    // Define instructions for PE1
    val inst_root1 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left1 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )
    val inst_right1 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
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
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),

      // Tree 1
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left0 = Seq(
      // Tree 0
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U),

      // Tree 1
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 2.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right0 = Seq(
      // Tree 0
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),

      // Tree 1
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 1.U, _.rightChildInfo -> 0.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )

    // Define instructions for PE1
    val inst_root1 = Seq(
      // Tree 0
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left1 = Seq(
      // Tree 0
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )
    val inst_right1 = Seq(
      // Tree 0
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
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
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
    )
    val inst_left0 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U),
    )
    val inst_right0 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
    )

    // Define instructions for PE1
    val inst_root1 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left1 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )
    val inst_right1 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 1.U)
    )

    // Define instructions for PE2
    val inst_root2 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left2 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 2.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right2 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 1.U, _.rightChildInfo -> 0.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )

    // Define instructions for PE3
    val inst_root3 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> false.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> true.B, _.rightChildType -> true.B, _.depth_indicator -> 0.U)
    )
    val inst_left3 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 2.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
    )
    val inst_right3 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 1.U, _.rightChildInfo -> 0.U, _.leftChildType -> false.B, _.rightChildType -> false.B, _.depth_indicator -> 0.U)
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
  */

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

    val inst_lo0 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.root_leftChildType -> false.B, _.left_depth_indicator -> 0.U, _.left_rightChildInfo -> 0.U, _.left_threshold -> 0.0.F(16.W, 8.BP), _.is_valid -> true.B, _.root_depth_indicator -> 0.U, _.left_leftChildInfo -> 0.U, _.root_threshold -> 1.0.F(16.W, 8.BP))
    )
    val inst_hi0 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.right_rightChildType -> true.B, _.right_leftChildType -> false.B, _.left_rightChildType -> false.B, _.right_attr_id -> 1.U, _.left_attr_id -> 0.U, _.left_leftChildType -> false.B, _.root_attr_id -> 0.U, _.right_rightChildInfo -> 0.U, _.root_rightChildType -> true.B, _.right_depth_indicator -> 1.U, _.right_leftChildInfo -> 1.U, _.right_threshold -> 1.0.F(16.W, 8.BP))
    )

    val inst_lo1 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.root_leftChildType -> false.B, _.left_depth_indicator -> 0.U, _.left_rightChildInfo -> 0.U, _.left_threshold -> 0.0.F(16.W, 8.BP), _.is_valid -> true.B, _.root_depth_indicator -> 2.U, _.left_leftChildInfo -> 2.U, _.root_threshold -> 1.0.F(16.W, 8.BP))
    )
    val inst_hi1 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.right_rightChildType -> false.B, _.right_leftChildType -> false.B, _.left_rightChildType -> false.B, _.right_attr_id -> 0.U, _.left_attr_id -> 0.U, _.left_leftChildType -> false.B, _.root_attr_id -> 2.U, _.right_rightChildInfo -> 0.U, _.root_rightChildType -> false.B, _.right_depth_indicator -> 0.U, _.right_leftChildInfo -> 3.U, _.right_threshold -> 0.0.F(16.W, 8.BP))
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

    test_circuit(circ_params, input_samples, Seq(inst_lo0, inst_lo1), Seq(inst_hi0, inst_hi1), expected_classes)
  }

  /*
  "Realistic test" in {
    // Define circuit parameters
    val circ_params = new CircParams(
      n_trees = 10,
      max_depth = 5,
      min_depth = 1,
      n_attr = 5,
      n_classes = 7,
      info_bit = 10,
      tree_bit = 8,
      n_paths = 1
    )

    val inst_root0 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.2850981056690216.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.032146155834198.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.2850981056690216.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.032146155834198.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.2850981056690216.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.032146155834198.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 10.U, _.rightChildInfo -> 11.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.2850981056690216.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 12.U, _.rightChildInfo -> 13.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 1.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.032146155834198.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 14.U, _.rightChildInfo -> 15.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 1.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.2850981056690216.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.032146155834198.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 3.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
    )
    val inst_left0 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.36717166006565094.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.5829906463623047.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.36717166006565094.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.5829906463623047.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 12.U, _.rightChildInfo -> 13.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.36717166006565094.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 16.U, _.rightChildInfo -> 17.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 2.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.5829906463623047.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 20.U, _.rightChildInfo -> 21.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 2.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.36717166006565094.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.5829906463623047.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
    )
    val inst_right0 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.9579574763774872.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.2948278337717056.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.9579574763774872.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 10.U, _.rightChildInfo -> 11.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.446377158164978.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 14.U, _.rightChildInfo -> 15.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.9579574763774872.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 18.U, _.rightChildInfo -> 19.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 2.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.446377158164978.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 22.U, _.rightChildInfo -> 23.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 2.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.7308288216590881.F(16.W, 8.BP), _.attr_id -> 4.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.2937137633562088.F(16.W, 8.BP), _.attr_id -> 4.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 1.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
    )
    val inst_root1 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.5805163979530334.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.31775645911693573.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.6546801626682281.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.48399245738983154.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.6145009994506836.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.9598333239555359.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 10.U, _.rightChildInfo -> 11.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.5184858441352844.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 12.U, _.rightChildInfo -> 13.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.8756121397018433.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 14.U, _.rightChildInfo -> 15.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.5805163979530334.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 16.U, _.rightChildInfo -> 17.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.2085035741329193.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 18.U, _.rightChildInfo -> 19.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.6546801626682281.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 20.U, _.rightChildInfo -> 21.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.66611248254776.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 22.U, _.rightChildInfo -> 0.U, _.leftChildType -> 1.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.6145009994506836.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 24.U, _.rightChildInfo -> 25.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.60238915681839.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 26.U, _.rightChildInfo -> 27.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.5445629358291626.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 28.U, _.rightChildInfo -> 29.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 2.785194158554077.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 30.U, _.rightChildInfo -> 0.U, _.leftChildType -> 1.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.5805163979530334.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.31775645911693573.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.7959310710430145.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.6762763857841492.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.6145009994506836.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.9598333239555359.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.2937137633562088.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 2.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.6377410888671875.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 3.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 2.U),
    )
    val inst_left1 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.4728962481021881.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 1.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.05529293790459633.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 4.U, _.rightChildInfo -> 5.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.24256198853254318.F(16.W, 8.BP), _.attr_id -> 4.U, _.leftChildInfo -> 8.U, _.rightChildInfo -> 9.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0041130185127258.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 12.U, _.rightChildInfo -> 13.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -1.8630762100219727.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 16.U, _.rightChildInfo -> 17.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.6537759900093079.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 20.U, _.leftChildType -> 0.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.8967272937297821.F(16.W, 8.BP), _.attr_id -> 4.U, _.leftChildInfo -> 23.U, _.rightChildInfo -> 24.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.861709862947464.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 27.U, _.rightChildInfo -> 28.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.4728962481021881.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.3228384107351303.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.8572410345077515.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.1028416752815247.F(16.W, 8.BP), _.attr_id -> 4.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -1.8630762100219727.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 2.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -2.4405242204666138.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 2.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.2937137633562088.F(16.W, 8.BP), _.attr_id -> 4.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.8558105528354645.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
    )
    val inst_right1 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.39343443512916565.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.22245405614376068.F(16.W, 8.BP), _.attr_id -> 4.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 7.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.8546364605426788.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 10.U, _.rightChildInfo -> 11.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.6119325160980225.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 14.U, _.rightChildInfo -> 15.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -1.6296992301940918.F(16.W, 8.BP), _.attr_id -> 3.U, _.leftChildInfo -> 18.U, _.rightChildInfo -> 19.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.8950420022010803.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 21.U, _.rightChildInfo -> 22.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.33484210073947906.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 25.U, _.rightChildInfo -> 26.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.0367586016654968.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 29.U, _.rightChildInfo -> 30.U, _.leftChildType -> 1.B, _.rightChildType -> 1.B, _.depth_indicator -> 4.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.39343443512916565.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.00106397969648242.F(16.W, 8.BP), _.attr_id -> 2.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.3416551351547241.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.5920484960079193.F(16.W, 8.BP), _.attr_id -> 1.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> -0.8950420022010803.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 3.U, _.rightChildInfo -> 5.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 1.772083818912506.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 6.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 3.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
    )
    val inst_root2 = Seq(
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.8021999001502991.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.9039561748504639.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.6094692945480347.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 3.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.36367398500442505.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 2.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.357714518904686.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.10237186029553413.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.307256355881691.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 4.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.1849006749689579.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.28871722519397736.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.446377158164978.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 2.0200858116149902.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 3.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.1911947131156921.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.9268918037414551.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.8309897184371948.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.6695123910903931.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 2.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.66611248254776.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.39524680376052856.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.7668277025222778.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 2.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.6062822937965393.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 5.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.5920484960079193.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.809384822845459.F(16.W, 8.BP), _.attr_id -> 3.U, _.is_valid -> true.B, _.leftChildInfo -> 2.U, _.rightChildInfo -> 4.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.3587550520896912.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 3.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.0427131056785583.F(16.W, 8.BP), _.attr_id -> 2.U, _.is_valid -> true.B, _.leftChildInfo -> 5.U, _.rightChildInfo -> 4.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -1.045532464981079.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.1122932992875576.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.6510672569274902.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> -0.2085035741329193.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.2937137633562088.F(16.W, 8.BP), _.attr_id -> 4.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 6.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 1.6907197833061218.F(16.W, 8.BP), _.attr_id -> 0.U, _.is_valid -> true.B, _.leftChildInfo -> 6.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 0.9362424612045288.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 0.U, _.rightChildInfo -> 3.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
      (new StumpInstLo(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.threshold -> 2.785194158554077.F(16.W, 8.BP), _.attr_id -> 1.U, _.is_valid -> true.B, _.leftChildInfo -> 3.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 4.U),
    )
    val inst_left2 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
    )
    val inst_right2 = Seq(
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
      (new StumpInstHi(circ_params.attr_bit, circ_params.info_bit)).Lit(_.padding1 -> 0.U, _.padding2 -> 0.U, _.padding3 -> 0.U, _.threshold -> 0.F(16.W, 8.BP), _.attr_id -> 0.U, _.leftChildInfo -> 0.U, _.rightChildInfo -> 0.U, _.leftChildType -> 0.B, _.rightChildType -> 0.B, _.depth_indicator -> 0.U),
    )

    val input_samples = Seq(
      gen_input_sample(Seq( 0.93163271, -0.85791312,  1.04560679,  0.94390864,  0.80505582), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq(-0.26917454, -0.84180154, -0.14518275, -0.26803132, -0.37076392), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq( 1.77830611, -0.74252396,  1.8810801 ,  1.78741885,  1.64899096), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq( 1.21583436, -0.76754611,  1.32409789,  1.22507871,  1.08952834), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq(0.23130592, 1.09816588, 0.06608636, 0.21674467, 0.35938221     ), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq(-1.83431711, -0.85667849, -1.70089166, -1.8387055 , -1.91639793), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq(-1.64620826,  1.3144304 , -1.87374821, -1.68357719, -1.40197679), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq( 1.1497277 , -0.77008739,  1.24727276,  1.14751456,  1.013669  ), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
      gen_input_sample(Seq(-0.56103694,  1.03132926, -0.69256181, -0.6073745 , -0.56041226), 0, 0, Seq(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), Seq(1.0, 1.0, 1.0, 1.0, 1.0), circ_params),
    )

    val expected_classes = Seq(0)

    test_circuit(circ_params, input_samples, Seq(inst_root0, inst_root1, inst_root2), Seq(inst_left0, inst_left1, inst_left2), Seq(inst_right0, inst_right1, inst_right2), expected_classes)
  }*/
}