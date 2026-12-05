import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.address.Address;
import ghidra.program.model.address.AddressSet;
import ghidra.program.model.listing.Function;
import java.nio.file.*;
import java.util.*;
public class DecompileNative extends GhidraScript {
 public void run() throws Exception {
  println("IMAGE BASE "+currentProgram.getImageBase());
  String[] args=getScriptArgs(); Path out=Paths.get(args[1]);Files.createDirectories(out);
  DecompInterface decomp=new DecompInterface();decomp.openProgram(currentProgram);
  for(String row:Files.readAllLines(Paths.get(args[0]))) {
   if(monitor.isCancelled()) break;
   String[] parts=row.split("\t",3); Address a=toAddr(parts[0]).add(currentProgram.getImageBase().getOffset());
   if(getInstructionAt(a)==null) disassemble(a);
   Function f=getFunctionAt(a);if(f==null){disassemble(a);f=createFunction(a,null);}
   if(f==null){println("NO FUNCTION "+row);continue;}
   f.setBody(new AddressSet(a,a.add(Long.parseLong(parts[2])-1)));
   DecompileResults r=decomp.decompileFunction(f,25,monitor);
   String body=r.decompileCompleted()?r.getDecompiledFunction().getC():r.getErrorMessage();
   Files.writeString(out.resolve(parts[0]+".c"),"// "+row+"\n"+body);
   println("DECOMPILED "+parts[0]+" "+f.getName()+" "+body.length());
  }
  decomp.dispose();
 }
}
